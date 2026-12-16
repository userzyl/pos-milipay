package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.crypto.SecretCipher;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.MerchantQualificationRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.Update;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.MerchantQualificationPO;
import com.pay.milipay.merchant.service.MerchantQualificationService;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * S04 / §6.12 资质台账实现。
 *
 * <p>证件号只存密文与后 4 位（SecretCipher，与 KYC 同口径）；到期巡检对
 * 30/15/7 天梯度全量启用（39 号清单遗留 §6.12 ①：15 天档 QUALIFICATION_EXPIRE_15D，
 * AlertApi existsOpen 防刷屏）。</p>
 *
 * <p>年检周期提醒口径（39 号清单遗留 §6.12 ②）：台账（merchant_qualification）
 * 无 annual/年检日独立字段，无独立数据来源；统一按 {@code expire_at} 与上述
 * 30/15/7 天梯度提醒（LICENSE 等年检型证照同口径，年检到期日即登记进 expire_at）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantQualificationServiceImpl implements MerchantQualificationService {

    private static final Logger log = LoggerFactory.getLogger(MerchantQualificationServiceImpl.class);

    private static final Set<String> QUAL_TYPES = Set.of("LICENSE", "LEGAL_ID", "BASIC_ACCOUNT",
            "FOOD_LICENSE", "ICP_EDI", "SPECIAL_INDUSTRY", "STORE_PHOTO");
    private static final Set<String> ACTIVE_FOR_PATROL = Set.of("PENDING", "APPROVED");
    private static final int WARN_30 = 30;
    private static final int WARN_15 = 15;
    private static final int WARN_7 = 7;

    private final MerchantQualificationRepository qualificationMapper;
    private final MchProfileRepository mchMapper;
    private final ObjectProvider<SecretCipher> cipherProvider;
    private final ObjectProvider<AlertApi> alertApiProvider;
    private final TransactionTemplate tenantTx;

    /** KYC 主档（§6.12.4 材料一致性校验）；可选装配，缺失时只做商户主体名称比对。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.repository.KycRepository kycRepository;

    public MerchantQualificationServiceImpl(MerchantQualificationRepository qualificationMapper,
                                            MchProfileRepository mchMapper,
                                            ObjectProvider<SecretCipher> cipherProvider,
                                            ObjectProvider<AlertApi> alertApiProvider,
                                            @Qualifier("tenantTransactionManager")
                                            PlatformTransactionManager tenantManager) {
        this.qualificationMapper = qualificationMapper;
        this.mchMapper = mchMapper;
        this.cipherProvider = cipherProvider;
        this.alertApiProvider = alertApiProvider;
        this.tenantTx = new TransactionTemplate(tenantManager);
    }

    @Override
    public QualificationView create(CreateCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.mchNo())
                || isBlank(command.qualType()) || isBlank(command.certName())
                || isBlank(command.mediaRef())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if (!QUAL_TYPES.contains(command.qualType())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "资质类型非法: " + command.qualType());
        }
        SecretCipher cipher = cipherProvider.getIfAvailable();
        if (cipher == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                    "加密服务不可用，证件号禁止明文落库");
        }
        MchProfilePO mch = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", command.tenantId()).eq("mch_no", command.mchNo())
                .last("LIMIT 1"));
        if (mch == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在");
        }
        return tenantTx.execute(tx -> {
            // 换证 = 同类型版本递增；现行最新版本置 RETIRED 保留可回溯（§6.12.4）
            MerchantQualificationPO latest = qualificationMapper.selectOne(
                    new Query<MerchantQualificationPO>()
                            .eq("tenant_id", command.tenantId())
                            .eq("mch_no", command.mchNo())
                            .eq("qual_type", command.qualType())
                            .orderByDesc("version_no").last("LIMIT 1"));
            int nextVersion = latest == null || latest.versionNo == null
                    ? 1 : latest.versionNo + 1;
            if (latest != null && !"RETIRED".equals(latest.status)) {
                latest.status = "RETIRED";
                latest.updatedAt = LocalDateTime.now();
                qualificationMapper.update(latest, new Update<MerchantQualificationPO>()
                        .eq("id", latest.id).eq("tenant_id", latest.tenantId));
            }
            MerchantQualificationPO po = new MerchantQualificationPO();
            po.version = 0;
            po.createdAt = LocalDateTime.now();
            po.updatedAt = LocalDateTime.now();
            po.createdBy = isBlank(command.operator()) ? "system" : command.operator();
            po.qualId = "Q" + System.currentTimeMillis()
                    + UUID.randomUUID().toString().substring(0, 4);
            po.tenantId = command.tenantId();
            po.mchNo = command.mchNo();
            po.spNo = command.spNo() == null ? mch.spNo : command.spNo();
            po.qualType = command.qualType();
            po.certName = command.certName();
            po.certNoCipher = isBlank(command.certNo()) ? null : cipher.encrypt(command.tenantId(),
                    command.certNo());
            po.certNoTail = isBlank(command.certNo()) ? null
                    : command.certNo().replaceAll("\\s+", "")
                    .substring(Math.max(0, command.certNo().replaceAll("\\s+", "").length() - 4));
            po.effectiveFrom = command.effectiveFrom() == null
                    ? LocalDateTime.now() : command.effectiveFrom();
            po.expireAt = command.expireAt();
            po.issuer = command.issuer();
            po.mediaRef = command.mediaRef();
            po.status = "PENDING";
            po.versionNo = nextVersion;
            po.channelCodes = command.channelCodes();
            po.remark = command.remark();
            qualificationMapper.insert(po);
            return toView(po);
        });
    }

    @Override
    public List<QualificationView> list(String tenantId, String mchNo) {
        if (isBlank(tenantId) || isBlank(mchNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return qualificationMapper.selectList(new Query<MerchantQualificationPO>()
                        .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                        .orderByDesc("version_no").orderByAsc("id"))
                .stream().map(this::toView).toList();
    }

    @Override
    public int expirePatrol(LocalDateTime now) {
        int processed = 0;
        List<MerchantQualificationPO> rows = qualificationMapper.selectList(
                new Query<MerchantQualificationPO>()
                        .in("status", ACTIVE_FOR_PATROL)
                        .isNotNull("expire_at")
                        .le("expire_at", now.plusDays(WARN_30))
                        .orderByAsc("expire_at").last("LIMIT 500"));
        for (MerchantQualificationPO po : rows) {
            processed++;
            long daysLeft = ChronoUnit.DAYS.between(now.toLocalDate(),
                    po.expireAt.toLocalDate());
            String ref = po.tenantId + ":" + po.mchNo + ":" + po.qualType + ":v"
                    + po.versionNo;
            if (daysLeft < 0) {
                // 到期：置 EXPIRED（§6.12.3 过期处置：限制新增交易由交易闸门联动，见 MerchantQueryApi.hasExpiredQualification）
                po.status = "EXPIRED";
                po.updatedAt = now;
                qualificationMapper.update(po, new Update<MerchantQualificationPO>()
                        .eq("id", po.id).eq("tenant_id", po.tenantId));
                raiseAlert("QUALIFICATION_EXPIRED", ref,
                        po.mchNo + " 资质 " + po.qualType + " 已过期");
            } else if (daysLeft <= WARN_7) {
                raiseAlert("QUALIFICATION_EXPIRE_7D", ref,
                        po.mchNo + " 资质 " + po.qualType + " 将在 " + daysLeft + " 天到期");
            } else if (daysLeft <= WARN_15) {
                // 39 号清单遗留（§6.12 ①）：15 天预警档，existsOpen 防刷屏
                raiseAlert("QUALIFICATION_EXPIRE_15D", ref,
                        po.mchNo + " 资质 " + po.qualType + " 将在 " + daysLeft + " 天到期");
            } else {
                raiseAlert("QUALIFICATION_EXPIRE_30D", ref,
                        po.mchNo + " 资质 " + po.qualType + " 将在 " + daysLeft + " 天到期");
            }
        }
        return processed;
    }

    /**
     * 39 号清单遗留（§6.12 ③）：到期统计——days 天内将到期的现行资质（PENDING/APPROVED）
     * 按商户去重，返回商户清单（到期资质数 + 最早到期时间）。
     */
    @Override
    public ExpiringView expiring(int days, LocalDateTime now) {
        if (days <= 0) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "days 必须为正整数");
        }
        if (now == null) {
            now = LocalDateTime.now();
        }
        List<MerchantQualificationPO> rows = qualificationMapper.selectList(
                new Query<MerchantQualificationPO>()
                        .in("status", ACTIVE_FOR_PATROL)
                        .isNotNull("expire_at")
                        .le("expire_at", now.plusDays(days))
                        .orderByAsc("expire_at").orderByAsc("id"));
        java.util.Map<String, ExpiringMerchant> grouped = new java.util.LinkedHashMap<>();
        for (MerchantQualificationPO po : rows) {
            String key = po.tenantId + ":" + po.mchNo;
            ExpiringMerchant existing = grouped.get(key);
            // 保留最早到期时间（rows 按 expire_at 升序，后续行不得覆盖已有最早值）
            grouped.put(key, existing == null
                    ? new ExpiringMerchant(po.tenantId, po.mchNo, 1, po.expireAt)
                    : new ExpiringMerchant(po.tenantId, po.mchNo,
                            existing.expiringCount() + 1, existing.earliestExpireAt()));
        }
        return new ExpiringView(days, List.copyOf(grouped.values()));
    }

    // =====================================================================
    // §6.12 资质台账补全实现
    // =====================================================================

    /** 资质类型别名 → 落库枚举（前端/渠道编码与历史数据口径不完全一致）。 */
    private static String normalizeType(String raw) {
        String value = raw == null ? "" : raw.trim().toUpperCase(java.util.Locale.ROOT);
        return switch (value) {
            case "BUSINESS_LICENSE", "LICENSE" -> "LICENSE";
            case "LEGAL_ID", "ID_CARD" -> "LEGAL_ID";
            case "ACCOUNT_LICENSE", "ACCOUNT_PROOF", "BASIC_ACCOUNT", "BANK_ACCOUNT" ->
                    "BASIC_ACCOUNT";
            case "FOOD_LICENSE" -> "FOOD_LICENSE";
            case "ICP_LICENSE", "ICP_EDI", "EDI_LICENSE" -> "ICP_EDI";
            case "SPECIAL_LICENSE", "SPECIAL_PERMIT", "SPECIAL_INDUSTRY" -> "SPECIAL_INDUSTRY";
            case "STORE_PHOTO" -> "STORE_PHOTO";
            default -> throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "资质类型非法: " + raw);
        };
    }

    /** 类目 → 必备资质（§6.12.2 / §6.12.5）：与前端 CATEGORY_REQUIRED_QUALS 同口径。 */
    private record CategoryRequirement(String code, String name, List<String> required) {
    }

    private static final List<CategoryRequirement> CATEGORY_REQUIREMENTS = List.of(
            new CategoryRequirement("5812", "餐饮（正餐）", List.of("LICENSE", "FOOD_LICENSE")),
            new CategoryRequirement("5814", "餐饮（快餐/奶茶）", List.of("LICENSE", "FOOD_LICENSE")),
            new CategoryRequirement("5411", "便利店 / 超市", List.of("LICENSE", "FOOD_LICENSE")),
            new CategoryRequirement("6513", "物业 / 房产管理", List.of("LICENSE")),
            new CategoryRequirement("7372", "互联网信息服务", List.of("LICENSE", "ICP_EDI")),
            new CategoryRequirement("8011", "医疗健康", List.of("LICENSE", "SPECIAL_INDUSTRY")));

    private static final java.util.Map<String, String> TYPE_LABELS = java.util.Map.of(
            "LICENSE", "营业执照", "LEGAL_ID", "法人身份证",
            "BASIC_ACCOUNT", "开户许可证 / 基本存款账户信息",
            "FOOD_LICENSE", "食品经营许可证", "ICP_EDI", "ICP / EDI 许可证",
            "SPECIAL_INDUSTRY", "特殊行业许可", "STORE_PHOTO", "门店照片 / 经营场所证明");

    private static final java.util.Set<String> CATEGORY_REQUIRED_TYPES =
            java.util.Set.of("FOOD_LICENSE", "ICP_EDI", "SPECIAL_INDUSTRY");

    @Override
    public QualificationDetail submit(SubmitCommand command) {
        if (command == null || isBlank(command.tenantId()) || isBlank(command.mchNo())
                || isBlank(command.qualType()) || isBlank(command.certNo())
                || isBlank(command.qualName()) || isBlank(command.issuer())
                || isBlank(command.mediaRef())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "资质提交必填：类型、证件号、证件名称、发证机关、有效期、扫描件");
        }
        if (command.validFrom() == null || command.validTo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "有效期起/止必填（长期证件填 9999-12-31）");
        }
        if (command.validTo().isBefore(command.validFrom())) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "有效期止不得早于有效期起");
        }
        String type = normalizeType(command.qualType());
        MchProfilePO mch = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", command.tenantId()).eq("mch_no", command.mchNo())
                .last("LIMIT 1"));
        if (mch == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在");
        }
        assertMaterialConsistent(type, command, mch);
        CreateCommand create = new CreateCommand(command.tenantId(), command.mchNo(), mch.spNo,
                type, command.qualName(), command.certNo(), command.validFrom(),
                command.validTo(), command.issuer(), command.mediaRef(), null, null,
                command.operator());
        QualificationView created = create(create);
        // 年检状态独立列（§6.12.3）：新建时按入参写入，缺省 NOT_REQUIRED（不默认"长期"）。
        MerchantQualificationPO saved = requireByQualNo(created.qualId());
        saved.annualCheck = isBlank(command.annualCheck())
                ? "NOT_REQUIRED" : command.annualCheck().trim().toUpperCase(java.util.Locale.ROOT);
        qualificationMapper.updateById(saved);
        return toDetail(saved, mch.mchName);
    }

    /** §6.12.4 材料一致性：证件名称/法人必须与 KYC 一致，不一致指出冲突字段。 */
    private void assertMaterialConsistent(String type, SubmitCommand command, MchProfilePO mch) {
        if ("LICENSE".equals(type) && !isBlank(mch.mchName)
                && !command.qualName().trim().equals(mch.mchName.trim())) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "材料不一致（字段 qual_name）：证件名称「" + command.qualName()
                            + "」与商户主体名称「" + mch.mchName + "」不一致");
        }
        if (kycRepository == null) {
            return;
        }
        com.pay.milipay.merchant.repository.model.KycPO kyc = kycRepository.selectOne(
                new Query<com.pay.milipay.merchant.repository.model.KycPO>()
                        .eq("tenant_id", command.tenantId()).eq("mch_no", command.mchNo())
                        .orderByDesc("id").last("LIMIT 1"));
        if (kyc == null) {
            return;
        }
        if ("LEGAL_ID".equals(type) && !isBlank(kyc.legalName)
                && !command.qualName().trim().equals(kyc.legalName.trim())) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "材料不一致（字段 qual_name）：证件名称「" + command.qualName()
                            + "」与 KYC 法定代表人「" + kyc.legalName + "」不一致");
        }
        if ("LEGAL_ID".equals(type) && !isBlank(kyc.legalIdTail)
                && !command.certNo().replaceAll("\\s+", "").endsWith(kyc.legalIdTail)) {
            throw new BizException(CommonErrorCode.PARAM_INVALID,
                    "材料不一致（字段 cert_no）：证件号后四位与 KYC 法人证件号不一致");
        }
    }

    @Override
    public List<QualificationDetail> listAll(String status, String keyword) {
        Query<MerchantQualificationPO> query = new Query<>();
        String mapped = mapListStatus(status);
        if (mapped != null) {
            query.eq("status", mapped);
        }
        List<MerchantQualificationPO> rows = qualificationMapper.selectList(
                query.orderByDesc("id").last("LIMIT 500"));
        List<QualificationDetail> result = new java.util.ArrayList<>();
        String kw = keyword == null ? null : keyword.trim();
        boolean expiringOnly = "EXPIRING".equalsIgnoreCase(status == null ? "" : status.trim());
        LocalDateTime now = LocalDateTime.now();
        for (MerchantQualificationPO po : rows) {
            MchProfilePO mch = mchMapper.selectOne(new Query<MchProfilePO>()
                    .eq("tenant_id", po.tenantId).eq("mch_no", po.mchNo).last("LIMIT 1"));
            String mchName = mch == null ? po.mchNo : mch.mchName;
            if (kw != null && !kw.isEmpty()
                    && !contains(po.mchNo, kw) && !contains(mchName, kw)
                    && !contains(po.certName, kw) && !contains(po.certNoTail, kw)
                    && !contains(po.qualId, kw)) {
                continue;
            }
            if (expiringOnly && (po.expireAt == null
                    || po.expireAt.isBefore(now) || po.expireAt.isAfter(now.plusDays(30)))) {
                continue;
            }
            result.add(toDetail(po, mchName));
        }
        return result;
    }

    @Override
    public QualificationDetail approve(String qualNo, String reviewer) {
        MerchantQualificationPO po = requireByQualNo(qualNo);
        if (!"PENDING".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "只有待审资质可审核通过，当前: " + po.status);
        }
        po.status = "APPROVED";
        po.updatedAt = LocalDateTime.now();
        po.updatedBy = isBlank(reviewer) ? "system" : reviewer;
        po.version = po.version == null ? 1 : po.version + 1;
        qualificationMapper.updateById(po);
        return toDetail(po, mchNameOf(po));
    }

    @Override
    public QualificationDetail reject(String qualNo, String reason, String reviewer) {
        if (isBlank(reason)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "驳回必须填写原因");
        }
        MerchantQualificationPO po = requireByQualNo(qualNo);
        if (!"PENDING".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "只有待审资质可驳回，当前: " + po.status);
        }
        po.status = "REJECTED";
        po.rejectReason = reason;
        po.updatedAt = LocalDateTime.now();
        po.updatedBy = isBlank(reviewer) ? "system" : reviewer;
        po.version = po.version == null ? 1 : po.version + 1;
        qualificationMapper.updateById(po);
        return toDetail(po, mchNameOf(po));
    }

    @Override
    public List<CategoryGateView> categoryGates(String tenantId, String mchNo) {
        if (isBlank(tenantId) || isBlank(mchNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        List<MerchantQualificationPO> rows = qualificationMapper.selectList(
                new Query<MerchantQualificationPO>()
                        .eq("tenant_id", tenantId).eq("mch_no", mchNo));
        LocalDateTime now = LocalDateTime.now();
        List<CategoryGateView> gates = new java.util.ArrayList<>();
        for (CategoryRequirement requirement : CATEGORY_REQUIREMENTS) {
            List<String> missing = new java.util.ArrayList<>();
            List<String> expired = new java.util.ArrayList<>();
            for (String required : requirement.required()) {
                List<MerchantQualificationPO> matched = rows.stream()
                        .filter(row -> required.equals(row.qualType))
                        .toList();
                if (matched.isEmpty()) {
                    missing.add(TYPE_LABELS.getOrDefault(required, required));
                    continue;
                }
                boolean valid = matched.stream().anyMatch(row -> "APPROVED".equals(row.status)
                        && (row.expireAt == null || !row.expireAt.isBefore(now)));
                if (!valid) {
                    expired.add(TYPE_LABELS.getOrDefault(required, required));
                }
            }
            gates.add(new CategoryGateView(requirement.code(), requirement.name(),
                    missing.isEmpty() && expired.isEmpty(), List.copyOf(missing),
                    List.copyOf(expired)));
        }
        return gates;
    }

    @Override
    public List<QualificationDetail> listDetails(String tenantId, String mchNo) {
        if (isBlank(tenantId) || isBlank(mchNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        MchProfilePO mch = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo).last("LIMIT 1"));
        String mchName = mch == null ? mchNo : mch.mchName;
        return qualificationMapper.selectList(new Query<MerchantQualificationPO>()
                        .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                        .orderByDesc("version_no").orderByAsc("id"))
                .stream().map(po -> toDetail(po, mchName)).toList();
    }

    /** 按商户号解析租户；商户号全局唯一（§3.6），不存在按 404 返回。 */
    @Override
    public String resolveTenant(String tenantId, String mchNo) {
        if (!isBlank(tenantId)) {
            return tenantId;
        }
        if (isBlank(mchNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "tenant_id 与 mch_no 至少填一个");
        }
        MchProfilePO mch = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("mch_no", mchNo).orderByDesc("id").last("LIMIT 1"));
        if (mch == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在: " + mchNo);
        }
        return mch.tenantId;
    }

    private MerchantQualificationPO requireByQualNo(String qualNo) {        if (isBlank(qualNo)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "qual_no 必填");
        }
        MerchantQualificationPO po = qualificationMapper.selectOne(
                new Query<MerchantQualificationPO>().eq("qual_id", qualNo)
                        .orderByDesc("id").last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "资质不存在: " + qualNo);
        }
        return po;
    }

    private String mchNameOf(MerchantQualificationPO po) {
        MchProfilePO mch = mchMapper.selectOne(new Query<MchProfilePO>()
                .eq("tenant_id", po.tenantId).eq("mch_no", po.mchNo).last("LIMIT 1"));
        return mch == null ? po.mchNo : mch.mchName;
    }

    private QualificationDetail toDetail(MerchantQualificationPO po, String mchName) {
        String masked = isBlank(po.certNoTail) ? null : "****" + po.certNoTail;
        boolean channelMismatch = po.channelStatus != null
                && !po.channelStatus.equalsIgnoreCase(po.status);
        return new QualificationDetail(po.qualId, po.tenantId, po.mchNo, mchName, po.qualType,
                po.certName, masked, po.issuer, po.effectiveFrom, po.expireAt,
                po.annualCheck == null ? "NOT_REQUIRED" : po.annualCheck, po.status,
                po.versionNo, CATEGORY_REQUIRED_TYPES.contains(po.qualType),
                channelMismatch ? "MISMATCH:" + po.channelStatus : po.channelStatus,
                po.mediaRef, po.rejectReason);
    }

    private QualificationDetail toDetail(QualificationView view, String mchName) {
        String masked = isBlank(view.certNoTail()) ? null : "****" + view.certNoTail();
        return new QualificationDetail(view.qualId(), view.tenantId(), view.mchNo(), mchName,
                view.qualType(), view.certName(), masked, view.issuer(), view.effectiveFrom(),
                view.expireAt(), "NOT_REQUIRED", view.status(), view.versionNo(),
                CATEGORY_REQUIRED_TYPES.contains(view.qualType()), null, view.mediaRef(),
                view.rejectReason());
    }

    private static String mapListStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        return switch (status.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "PENDING_REVIEW", "PENDING" -> "PENDING";
            case "VALID", "APPROVED", "EXPIRING" -> "APPROVED";
            case "REJECTED" -> "REJECTED";
            case "EXPIRED" -> "EXPIRED";
            default -> status.trim().toUpperCase(java.util.Locale.ROOT);
        };
    }

    private static boolean contains(String value, String keyword) {
        return value != null && value.contains(keyword);
    }

    /** 告警统一走 AlertApi；existsOpen 防刷屏，缺装配/失败只记日志不阻塞巡检。 */
    private void raiseAlert(String ruleCode, String objectRef, String detail) {
        AlertApi alertApi = alertApiProvider.getIfAvailable();
        if (alertApi == null) {
            log.warn("qualification alert (AlertApi unavailable) rule={} ref={} {}",
                    ruleCode, objectRef, detail);
            return;
        }
        try {
            if (!alertApi.existsOpen(ruleCode, objectRef)) {
                alertApi.raise(AlertApi.LEVEL_P2, ruleCode, objectRef);
            }
        } catch (RuntimeException e) {
            log.warn("qualification alert raise failed rule={} ref={} err={}",
                    ruleCode, objectRef, e.getMessage());
        }
    }

    private QualificationView toView(MerchantQualificationPO po) {
        return new QualificationView(po.id, po.qualId, po.tenantId, po.mchNo, po.spNo,
                po.qualType, po.certName, po.certNoCipher != null && !po.certNoCipher.isBlank(),
                po.certNoTail, po.effectiveFrom, po.expireAt, po.issuer, po.mediaRef,
                po.status, po.rejectReason, po.versionNo, po.channelCodes, po.remark);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
