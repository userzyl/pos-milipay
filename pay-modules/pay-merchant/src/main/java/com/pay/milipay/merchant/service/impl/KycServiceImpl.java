package com.pay.milipay.merchant.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.risk.SanctionsScreeningApi;
import com.pay.milipay.crypto.SecretCipher;
import com.pay.milipay.merchant.repository.BeneficialOwnerRepository;
import com.pay.milipay.merchant.repository.KycRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.MerchantRiskAssessmentRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.Update;
import com.pay.milipay.merchant.repository.model.BeneficialOwnerPO;
import com.pay.milipay.merchant.repository.model.KycPO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.MerchantRiskAssessmentPO;
import com.pay.milipay.merchant.repository.model.SettlementAccountPO;
import com.pay.milipay.merchant.service.KycService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * CHN-07：KYC 提交 → 名单筛查 → 风险初评 → 人工审核。
 * 三张表同租户库事务写入；证件号只存密文与后 4 位。
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class KycServiceImpl implements KycService {

    private final KycRepository kycMapper;
    private final BeneficialOwnerRepository ownerMapper;
    private final MerchantRiskAssessmentRepository riskMapper;
    private final MchProfileRepository mchMapper;
    private final ObjectProvider<SecretCipher> cipherProvider;
    private final ObjectProvider<SanctionsScreeningApi> screeningProvider;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate tenantTx;

    /** §6.2 结算账户验真因子；可选装配（单测不装配时按未验真加分）。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.repository.SettlementAccountRepository
            settlementAccountRepository;

    /** §6.2 高类目风险（预付卡/虚拟币/成人/医美/教育预付费/医疗等）。 */
    private static final java.util.Set<String> HIGH_RISK_CATEGORIES = java.util.Set.of(
            "5967", "7273", "5933", "7994", "7995", "8011", "8299", "5942", "5944", "5122");

    public KycServiceImpl(KycRepository kycMapper, BeneficialOwnerRepository ownerMapper,
                          MerchantRiskAssessmentRepository riskMapper,
                          MchProfileRepository mchMapper,
                          ObjectProvider<SecretCipher> cipherProvider,
                          ObjectProvider<SanctionsScreeningApi> screeningProvider,
                          ObjectMapper objectMapper,
                          @Qualifier("tenantTransactionManager")
                          PlatformTransactionManager tenantManager) {
        this.kycMapper = kycMapper;
        this.ownerMapper = ownerMapper;
        this.riskMapper = riskMapper;
        this.mchMapper = mchMapper;
        this.cipherProvider = cipherProvider;
        this.screeningProvider = screeningProvider;
        this.objectMapper = objectMapper;
        this.tenantTx = new TransactionTemplate(tenantManager);
    }

    @Override
    public KycView submit(SubmitCommand command) {
        validate(command);
        MchProfilePO mch = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", command.tenantId()).eq("mch_no", command.mchNo()).last("LIMIT 1"));
        if (mch == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在");
        }
        KycPO latest = latest(command.tenantId(), command.mchNo());
        if (latest != null && !"REJECTED".equals(latest.status)) {
            throw new BizException(CommonErrorCode.ONBOARD_TYPE_CONFLICT, "该商户已存在进行中或已通过的 KYC");
        }
        String kycNo = "KYC" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        Screening screening = screen(command);
        RiskScore risk = score(mch, command.owners(), screening.status);

        KycPO kyc = new KycPO();
        kyc.kycNo = kycNo;
        kyc.tenantId = command.tenantId();
        kyc.mchNo = command.mchNo();
        kyc.spNo = isBlank(command.spNo()) ? (isBlank(mch.spNo) ? null : mch.spNo) : command.spNo();
        kyc.legalName = command.legalName();
        kyc.legalIdType = command.legalIdType();
        kyc.legalIdCipher = encrypt(command.tenantId(), command.legalIdNo());
        kyc.legalIdTail = last4(command.legalIdNo());
        kyc.contactName = command.contactName();
        kyc.contactPhoneTail = last4(command.contactPhone());
        kyc.status = "SUBMITTED";
        kyc.screeningStatus = screening.status;
        kyc.screeningRef = screening.ref;
        kyc.riskLevel = risk.level;
        kyc.submittedAt = LocalDateTime.now();
        kyc.nextReviewAt = risk.nextReviewAt;
        kyc.version = 0;

        List<BeneficialOwnerPO> owners = new ArrayList<>();
        for (int i = 0; i < command.owners().size(); i++) {
            OwnerInput input = command.owners().get(i);
            BeneficialOwnerPO owner = new BeneficialOwnerPO();
            owner.tenantId = command.tenantId();
            owner.mchNo = command.mchNo();
            owner.kycNo = kycNo;
            owner.ownerName = input.name();
            owner.ownerIdType = input.idType();
            owner.ownerIdCipher = encrypt(command.tenantId(), input.idNo());
            owner.ownerIdTail = last4(input.idNo());
            owner.nationality = input.nationality();
            owner.ownershipBp = input.ownershipBp() == null ? 0 : input.ownershipBp();
            owner.controller = Boolean.TRUE.equals(input.controller()) ? 1 : 0;
            SanctionsScreeningApi.Result result = screening.results.get(i);
            owner.screeningStatus = result.status().name();
            owner.screeningRef = result.ref();
            owner.status = "ACTIVE";
            owner.version = 0;
            owners.add(owner);
        }

        MerchantRiskAssessmentPO assessment = new MerchantRiskAssessmentPO();
        assessment.assessmentNo = "RA" + System.currentTimeMillis()
                + UUID.randomUUID().toString().substring(0, 4);
        assessment.tenantId = command.tenantId();
        assessment.mchNo = command.mchNo();
        assessment.kycNo = kycNo;
        assessment.entryMode = mch.entryMode;
        assessment.categoryCode = mch.categoryCode;
        assessment.score = risk.score;
        assessment.riskLevel = risk.level;
        assessment.factorsJson = risk.factorsJson;
        assessment.conclusion = risk.conclusion;
        assessment.status = "CURRENT";
        assessment.assessedBy = command.operator();
        assessment.assessedAt = LocalDateTime.now();
        assessment.nextReviewAt = risk.nextReviewAt;
        assessment.version = 0;

        tenantTx.executeWithoutResult(status -> {
            kycMapper.insert(kyc);
            owners.forEach(ownerMapper::insert);
            riskMapper.update(null, new Update<MerchantRiskAssessmentPO>()
                    .eq("tenant_id", command.tenantId()).eq("mch_no", command.mchNo())
                    .eq("status", "CURRENT")
                    .set("status", "SUPERSEDED"));
            riskMapper.insert(assessment);
        });
        return view(kyc, owners, assessment);
    }

    @Override
    public KycView approve(String tenantId, String mchNo, String reviewer, String conclusion) {
        KycPO kyc = requireLatest(tenantId, mchNo);
        if (!"SUBMITTED".equals(kyc.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "仅待审核 KYC 可通过");
        }
        if (!"CLEAR".equals(kyc.screeningStatus)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "名单筛查未通过，禁止审核通过");
        }
        MerchantRiskAssessmentPO risk = currentAssessment(tenantId, mchNo);
        if (risk != null && "L4".equals(risk.riskLevel) && isBlank(conclusion)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "L4 风险必须填写尽调结论");
        }
        kyc.status = "APPROVED";
        kyc.reviewedBy = reviewer;
        kyc.reviewedAt = LocalDateTime.now();
        kyc.conclusion = conclusion;
        kycMapper.update(kyc, new Update<KycPO>()
                .eq("id", kyc.id).eq("tenant_id", tenantId));
        return view(kyc, owners(tenantId, kyc.kycNo), risk);
    }

    @Override
    public KycView reject(String tenantId, String mchNo, String reason, String reviewer) {
        if (isBlank(reason)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "驳回原因必填");
        }
        KycPO kyc = requireLatest(tenantId, mchNo);
        if (!"SUBMITTED".equals(kyc.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "仅待审核 KYC 可驳回");
        }
        kyc.status = "REJECTED";
        kyc.rejectReason = reason;
        kyc.reviewedBy = reviewer;
        kyc.reviewedAt = LocalDateTime.now();
        kycMapper.update(kyc, new Update<KycPO>()
                .eq("id", kyc.id).eq("tenant_id", tenantId));
        return view(kyc, owners(tenantId, kyc.kycNo), currentAssessment(tenantId, mchNo));
    }

    @Override
    public KycView detail(String tenantId, String mchNo) {
        KycPO kyc = requireLatest(tenantId, mchNo);
        return view(kyc, owners(tenantId, kyc.kycNo), currentAssessment(tenantId, mchNo));
    }

    @Override
    public void requireApproved(String tenantId, String mchNo) {
        KycPO kyc = latest(tenantId, mchNo);
        if (kyc == null || !"APPROVED".equals(kyc.status)) {
            throw new BizException(CommonErrorCode.MCH_INFO_INCOMPLETE,
                    "KYC 未通过，禁止交易/转正");
        }
    }

    @Override
    public int markReviewsDue(LocalDateTime now) {
        List<KycPO> due = kycMapper.selectList(new Query<KycPO>()
                .eq("status", "APPROVED").le("next_review_at", now).last("LIMIT 1000"));
        for (KycPO kyc : due) {
            kyc.status = "REVIEW_DUE";
            kycMapper.update(kyc, new Update<KycPO>()
                    .eq("id", kyc.id).eq("tenant_id", kyc.tenantId));
        }
        return due.size();
    }

    private void validate(SubmitCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.mchNo())
                || isBlank(command.legalName()) || isBlank(command.legalIdType())
                || isBlank(command.legalIdNo()) || command.owners() == null
                || command.owners().isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        boolean identified = command.owners().stream().anyMatch(o ->
                o != null && (Boolean.TRUE.equals(o.controller())
                        || (o.ownershipBp() != null && o.ownershipBp() >= 2500)));
        if (!identified) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "必须识别至少一名持股≥25%或实际控制人");
        }
        for (OwnerInput owner : command.owners()) {
            if (owner == null || isBlank(owner.name()) || isBlank(owner.idType())
                    || isBlank(owner.idNo())) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "受益所有人信息不完整");
            }
        }
    }

    private Screening screen(SubmitCommand command) {
        SanctionsScreeningApi api = screeningProvider.getIfAvailable();
        if (api == null) {
            return new Screening("FAILED", "SCR-UNAVAILABLE",
                    List.of(new SanctionsScreeningApi.Result(
                            SanctionsScreeningApi.Status.FAILED, List.of(), "SCR-UNAVAILABLE")));
        }
        List<SanctionsScreeningApi.Result> results = new ArrayList<>();
        SanctionsScreeningApi.Result legal = api.screen(new SanctionsScreeningApi.Query(
                command.legalName(), command.legalIdNo(), "MCH"));
        results.add(legal);
        SanctionsScreeningApi.Status overall = legal.status();
        String ref = legal.ref();
        for (OwnerInput owner : command.owners()) {
            SanctionsScreeningApi.Result result = api.screen(
                    new SanctionsScreeningApi.Query(owner.name(), owner.idNo(), "USER"));
            results.add(result);
            if (result.status() == SanctionsScreeningApi.Status.HIT) {
                overall = SanctionsScreeningApi.Status.HIT;
            } else if (result.status() == SanctionsScreeningApi.Status.FAILED
                    && overall != SanctionsScreeningApi.Status.HIT) {
                overall = SanctionsScreeningApi.Status.FAILED;
            }
            if (ref == null) {
                ref = result.ref();
            }
        }
        return new Screening(overall.name(), ref, results);
    }

    private RiskScore score(MchProfilePO mch, List<OwnerInput> owners, String screeningStatus) {
        int score = 20;
        Map<String, Object> factors = new LinkedHashMap<>();
        if ("DIRECT".equalsIgnoreCase(mch.entryMode)) {
            score += 10;
            factors.put("directEntry", 10);
        }
        // §6.2 类目风险：预付卡/虚拟币/成人/医美/教育预付等高类目直接抬到中或高。
        if (mch.categoryCode != null && HIGH_RISK_CATEGORIES.contains(mch.categoryCode)) {
            score += 20;
            factors.put("categoryRisk", 20);
        }
        // §6.2 结算账户验真：一致且验真通过 → 减分；未验真/不一致 → 加分。
        SettlementAccountPO account = settlementAccountRepository == null ? null
                : settlementAccountRepository.selectOne(
                        new Query<SettlementAccountPO>().eq("tenant_id", mch.tenantId)
                                .eq("owner_type", "MCH").eq("owner_no", mch.mchNo)
                                .orderByDesc("id").last("LIMIT 1"));
        if (account != null && "NAME_MATCHED".equals(account.verifyResult)) {
            score = Math.max(0, score - 5);
            factors.put("settleAccountVerified", -5);
        } else if (account != null && account.verifyResult != null) {
            score += 15;
            factors.put("settleAccountMismatch", 15);
        }
        if ("HIT".equals(screeningStatus)) {
            score += 60;
            factors.put("screeningHit", 60);
        } else if ("FAILED".equals(screeningStatus)) {
            score += 40;
            factors.put("screeningFailed", 40);
        }
        if (owners.size() > 3) {
            score += 5;
            factors.put("manyOwners", 5);
        }
        boolean controller = owners.stream().anyMatch(o -> Boolean.TRUE.equals(o.controller()));
        if (!controller) {
            score += 10;
            factors.put("noController", 10);
        }
        String level = score < 25 ? "L1" : score < 50 ? "L2" : score < 75 ? "L3" : "L4";
        int months = switch (level) {
            // §6.2 复评周期：高风险每 6 个月、中风险每 12 个月、低风险每 24 个月。
            case "L1" -> 24;
            case "L2" -> 12;
            default -> 6;
        };
        String conclusion = "HIT".equals(screeningStatus) || "FAILED".equals(screeningStatus)
                ? "名单筛查需人工复核" : "自动初评通过";
        String json;
        try {
            json = objectMapper.writeValueAsString(factors);
        } catch (Exception e) {
            json = "{}";
        }
        return new RiskScore(score, level, json, conclusion, LocalDateTime.now().plusMonths(months));
    }

    private KycPO latest(String tenantId, String mchNo) {
        return kycMapper.selectOne(new Query<KycPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                .orderByDesc("id").last("LIMIT 1"));
    }

    private KycPO requireLatest(String tenantId, String mchNo) {
        KycPO kyc = latest(tenantId, mchNo);
        if (kyc == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "KYC 记录不存在");
        }
        return kyc;
    }

    private List<BeneficialOwnerPO> owners(String tenantId, String kycNo) {
        return ownerMapper.selectList(new Query<BeneficialOwnerPO>()
                .eq("tenant_id", tenantId).eq("kyc_no", kycNo).eq("status", "ACTIVE")
                .orderByAsc("id"));
    }

    private MerchantRiskAssessmentPO currentAssessment(String tenantId, String mchNo) {
        return riskMapper.selectOne(new Query<MerchantRiskAssessmentPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).eq("status", "CURRENT")
                .orderByDesc("id").last("LIMIT 1"));
    }

    private String encrypt(String tenantId, String plain) {
        if (isBlank(plain)) {
            return null;
        }
        SecretCipher cipher = cipherProvider.getIfAvailable();
        if (cipher == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "敏感字段加密服务不可用，禁止保存 KYC");
        }
        return cipher.encrypt(tenantId, plain);
    }

    private KycView view(KycPO kyc, List<BeneficialOwnerPO> owners, MerchantRiskAssessmentPO risk) {
        List<OwnerView> ownerViews = owners.stream().map(o -> new OwnerView(o.id, o.ownerName,
                o.ownerIdType, o.ownerIdTail, o.nationality,
                o.ownershipBp == null ? 0 : o.ownershipBp,
                o.controller != null && o.controller == 1, o.screeningStatus,
                o.screeningRef)).toList();
        RiskView riskView = risk == null ? null : new RiskView(risk.assessmentNo, risk.score,
                risk.riskLevel, risk.factorsJson, risk.conclusion, risk.status,
                risk.assessedAt, risk.nextReviewAt);
        return new KycView(kyc.kycNo, kyc.tenantId, kyc.mchNo, kyc.spNo, kyc.legalName,
                kyc.legalIdType, kyc.legalIdTail, kyc.status, kyc.screeningStatus,
                kyc.screeningRef, kyc.riskLevel, kyc.conclusion, kyc.rejectReason,
                kyc.submittedAt, kyc.reviewedBy, kyc.reviewedAt, kyc.nextReviewAt,
                ownerViews, riskView);
    }

    private static String last4(String value) {
        if (isBlank(value)) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= 4 ? trimmed : trimmed.substring(trimmed.length() - 4);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record Screening(String status, String ref,
                             List<SanctionsScreeningApi.Result> results) {
    }

    private record RiskScore(int score, String level, String factorsJson, String conclusion,
                             LocalDateTime nextReviewAt) {
    }
}
