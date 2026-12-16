package com.pay.milipay.merchant.service.impl;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.merchant.repository.ApplymentRepository;
import com.pay.milipay.merchant.repository.KycRepository;
import com.pay.milipay.merchant.repository.MchAppRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.MerchantDispositionRepository;
import com.pay.milipay.merchant.repository.MerchantQualificationRepository;
import com.pay.milipay.merchant.repository.QrCodeRepository;
import com.pay.milipay.merchant.repository.Query;
import com.pay.milipay.merchant.repository.RateVersionRepository;
import com.pay.milipay.merchant.repository.SpProfileRepository;
import com.pay.milipay.merchant.repository.StoreRepository;
import com.pay.milipay.merchant.repository.TerminalRepository;
import com.pay.milipay.merchant.repository.model.ApplymentPO;
import com.pay.milipay.merchant.repository.model.KycPO;
import com.pay.milipay.merchant.repository.model.MchAppPO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.MerchantDispositionPO;
import com.pay.milipay.merchant.repository.model.MerchantQualificationPO;
import com.pay.milipay.merchant.repository.model.QrCodePO;
import com.pay.milipay.merchant.repository.model.RateVersionPO;
import com.pay.milipay.merchant.repository.model.SpProfilePO;
import com.pay.milipay.merchant.repository.model.StorePO;
import com.pay.milipay.merchant.repository.model.TerminalPO;
import com.pay.milipay.merchant.service.MerchantListQueryService;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 商户列表/详情聚合实现（§6.11.2）。
 *
 * <p>分页在内存完成（候选集上限 500），因为筛选包含跨表条件（KYC 手机尾号、
 * 资质即将到期、待办数）且需要按派生列排序；数据量超出后应改为专用查询表，
 * 这里保留限制而不是静默截断。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantListQueryServiceImpl implements MerchantListQueryService {

    private static final int MAX_CANDIDATES = 500;
    private static final Set<String> PENDING_APPLY =
            Set.of("SUBMITTED", "REVIEWING", "REPORTING", "APPROVING");

    private final MchProfileRepository mchRepository;
    private final SpProfileRepository spRepository;
    private final KycRepository kycRepository;
    private final RateVersionRepository rateRepository;
    private final ApplymentRepository applymentRepository;
    private final MchAppRepository appRepository;
    private final StoreRepository storeRepository;
    private final TerminalRepository terminalRepository;
    private final QrCodeRepository qrRepository;
    private final MerchantQualificationRepository qualificationRepository;
    private final MerchantDispositionRepository dispositionRepository;

    public MerchantListQueryServiceImpl(MchProfileRepository mchRepository,
                                        SpProfileRepository spRepository,
                                        KycRepository kycRepository,
                                        RateVersionRepository rateRepository,
                                        ApplymentRepository applymentRepository,
                                        MchAppRepository appRepository,
                                        StoreRepository storeRepository,
                                        TerminalRepository terminalRepository,
                                        QrCodeRepository qrRepository,
                                        MerchantQualificationRepository qualificationRepository,
                                        MerchantDispositionRepository dispositionRepository) {
        this.mchRepository = mchRepository;
        this.spRepository = spRepository;
        this.kycRepository = kycRepository;
        this.rateRepository = rateRepository;
        this.applymentRepository = applymentRepository;
        this.appRepository = appRepository;
        this.storeRepository = storeRepository;
        this.terminalRepository = terminalRepository;
        this.qrRepository = qrRepository;
        this.qualificationRepository = qualificationRepository;
        this.dispositionRepository = dispositionRepository;
    }

    @Override
    public Page page(Filter filter) {
        int page = filter == null ? 1 : Math.max(1, filter.page());
        int size = filter == null ? 20 : Math.min(Math.max(filter.pageSize(), 1), 200);
        Query<MchProfilePO> query = new Query<>();
        if (filter != null) {
            if (notBlank(filter.status())) {
                query.eq("status", filter.status().trim().toUpperCase(Locale.ROOT));
            }
            if (notBlank(filter.spNo())) {
                query.eq("sp_no", filter.spNo().trim());
            }
            if (notBlank(filter.categoryCode())) {
                query.eq("category_code", filter.categoryCode().trim());
            }
            if (notBlank(filter.riskLevel())) {
                query.eq("risk_level", filter.riskLevel().trim().toUpperCase(Locale.ROOT));
            }
            if (notBlank(filter.reportStatus())) {
                query.eq("report_status", filter.reportStatus().trim().toUpperCase(Locale.ROOT));
            }
            if (filter.createdFrom() != null) {
                query.ge("created_at", filter.createdFrom());
            }
            if (filter.createdTo() != null) {
                query.le("created_at", filter.createdTo());
            }
        }
        List<MchProfilePO> candidates = mchRepository.selectList(
                query.orderByDesc("created_at").last("LIMIT " + MAX_CANDIDATES));
        String keyword = filter == null || filter.keyword() == null
                ? null : filter.keyword().trim();
        // 关联命中集：法人手机号后四位（KYC 尾号列）与资质即将到期（30 天）。
        Set<String> phoneHitMchNos = new HashSet<>();
        if (notBlank(keyword) && keyword.length() <= 4) {
            for (KycPO kyc : kycRepository.selectList(new Query<KycPO>()
                    .like("contact_phone_tail", keyword).last("LIMIT 200"))) {
                phoneHitMchNos.add(kyc.mchNo);
            }
        }
        Set<String> expiringMchNos = new HashSet<>();
        LocalDateTime now = LocalDateTime.now();
        for (MerchantQualificationPO po : qualificationRepository.selectList(
                new Query<MerchantQualificationPO>().in("status", List.of("PENDING", "APPROVED"))
                        .isNotNull("expire_at").le("expire_at", now.plusDays(30))
                        .last("LIMIT 500"))) {
            expiringMchNos.add(po.mchNo);
        }
        List<ListRow> rows = new ArrayList<>();
        for (MchProfilePO mch : candidates) {
            if (notBlank(keyword) && !(keyword.equalsIgnoreCase(mch.mchNo)
                    || contains(mch.mchName, keyword) || phoneHitMchNos.contains(mch.mchNo))) {
                continue;
            }
            KycPO kyc = latestKyc(mch.tenantId, mch.mchNo);
            if (filter != null && notBlank(filter.kycStatus())
                    && (kyc == null || !filter.kycStatus().trim().equalsIgnoreCase(kyc.status))) {
                continue;
            }
            boolean expiring = expiringMchNos.contains(mch.mchNo);
            if (filter != null && Boolean.TRUE.equals(filter.qualificationExpiring()) && !expiring) {
                continue;
            }
            long todo = todoCount(mch.tenantId, mch.mchNo);
            if (filter != null && Boolean.TRUE.equals(filter.hasTodo()) && todo <= 0) {
                continue;
            }
            RateVersionPO effective = rateRepository.selectOne(new Query<RateVersionPO>()
                    .eq("tenant_id", mch.tenantId).eq("mch_no", mch.mchNo)
                    .eq("status", "EFFECTIVE").orderByDesc("effective_from").last("LIMIT 1"));
            rows.add(new ListRow(mch.mchNo, mch.mchName, mch.tenantId, mch.spNo,
                    spName(mch.spNo), mch.entryMode, mch.categoryCode, mch.status, mch.riskLevel,
                    kyc == null ? null : kyc.status,
                    effective == null ? null : effective.versionNo,
                    effective == null ? null : effective.rateBp,
                    channelReport(mch), todo, expiring, mch.createdAt));
        }
        Comparator<ListRow> comparator = switch (filter == null || filter.sortBy() == null
                ? "" : filter.sortBy().trim().toLowerCase(Locale.ROOT)) {
            case "risk_level" -> Comparator.comparing(row ->
                    row.riskLevel() == null ? "" : row.riskLevel());
            case "todo_count" -> Comparator.comparingLong(ListRow::todoCount);
            default -> Comparator.comparing(row ->
                    row.createdAt() == null ? LocalDateTime.MIN : row.createdAt());
        };
        if (filter == null || !filter.ascending()) {
            comparator = comparator.reversed();
        }
        rows.sort(comparator);
        int from = Math.min((page - 1) * size, rows.size());
        int to = Math.min(from + size, rows.size());
        return new Page(List.copyOf(rows.subList(from, to)), rows.size(), to < rows.size());
    }

    @Override
    public Overview overview(String tenantId, String mchNo, String spNo) {
        Query<MchProfilePO> query = new Query<MchProfilePO>().eq("mch_no", mchNo);
        if (notBlank(tenantId)) {
            query.eq("tenant_id", tenantId);
        }
        MchProfilePO mch = mchRepository.selectOne(query.orderByDesc("id").last("LIMIT 1"));
        if (mch == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在");
        }
        if (notBlank(spNo) && !spNo.equals(mch.spNo)) {
            // 服务商视图只允许自家商户；越权 404 同形。
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND, "商户不存在");
        }
        ProfileView profile = new ProfileView(mch.mchNo, mch.mchName, mch.tenantId, mch.spNo,
                mch.entryMode, mch.categoryCode, mch.status, mch.riskLevel, mch.reportStatus,
                mch.contactName, mch.contactPhone, mch.address, mch.businessHours, mch.remark,
                mch.createdAt);
        KycPO kyc = latestKyc(mch.tenantId, mch.mchNo);
        KycRow kycRow = kyc == null ? null : new KycRow(kyc.kycNo, kyc.status, kyc.riskLevel,
                kyc.legalName, kyc.legalIdTail, kyc.contactPhoneTail, kyc.nextReviewAt,
                kyc.reviewedAt);
        List<SimpleRow> applications = new ArrayList<>();
        for (ApplymentPO po : applymentRepository.selectList(new Query<ApplymentPO>()
                .eq("tenant_id", mch.tenantId).eq("mch_no", mch.mchNo)
                .orderByDesc("id").last("LIMIT 10"))) {
            applications.add(new SimpleRow(po.applyNo, po.channelCode, po.status,
                    po.reportStatus));
        }
        List<RateRow> rates = new ArrayList<>();
        for (RateVersionPO po : rateRepository.selectList(new Query<RateVersionPO>()
                .eq("tenant_id", mch.tenantId).eq("mch_no", mch.mchNo)
                .orderByDesc("id").last("LIMIT 10"))) {
            rates.add(new RateRow(po.versionNo, po.rateBp, po.status, po.effectiveFrom,
                    po.confirmDocRef));
        }
        List<SimpleRow> apps = new ArrayList<>();
        for (MchAppPO po : appRepository.selectList(new Query<MchAppPO>()
                .eq("tenant_id", mch.tenantId).eq("mch_no", mch.mchNo).orderByDesc("id"))) {
            apps.add(new SimpleRow(po.appId, po.appName, po.status, po.signType));
        }
        List<SimpleRow> stores = new ArrayList<>();
        for (StorePO po : storeRepository.selectList(new Query<StorePO>()
                .eq("tenant_id", mch.tenantId).eq("mch_no", mch.mchNo).orderByDesc("id"))) {
            stores.add(new SimpleRow(po.storeNo, po.storeName, po.status, po.address));
        }
        List<SimpleRow> terminals = new ArrayList<>();
        for (TerminalPO po : terminalRepository.selectList(new Query<TerminalPO>()
                .eq("tenant_id", mch.tenantId).eq("mch_no", mch.mchNo).orderByDesc("id"))) {
            terminals.add(new SimpleRow(po.terminalNo, po.deviceType, po.status, po.bindStatus));
        }
        List<SimpleRow> qrcodes = new ArrayList<>();
        for (QrCodePO po : qrRepository.selectList(new Query<QrCodePO>()
                .eq("tenant_id", mch.tenantId).eq("mch_no", mch.mchNo).orderByDesc("id"))) {
            qrcodes.add(new SimpleRow(po.qrNo, po.qrType, po.status, po.amountMode));
        }
        List<RestrictionRow> restrictions = new ArrayList<>();
        for (MerchantDispositionPO po : dispositionRepository.selectList(
                new Query<MerchantDispositionPO>().eq("mch_no", mch.mchNo)
                        .gt("deadline", now()).orderByDesc("id").last("LIMIT 50"))) {
            restrictions.add(new RestrictionRow(po.dispositionNo, po.scope, po.scopeValue,
                    po.reason, po.deadline));
        }
        List<QualificationRow> qualifications = new ArrayList<>();
        for (MerchantQualificationPO po : qualificationRepository.selectList(
                new Query<MerchantQualificationPO>().eq("tenant_id", mch.tenantId)
                        .eq("mch_no", mch.mchNo).orderByDesc("version_no"))) {
            qualifications.add(new QualificationRow(po.qualId, po.qualType, po.status,
                    po.certName, po.expireAt, po.channelStatus));
        }
        List<String> unavailable = new ArrayList<>();
        unavailable.add("最近交易：依赖交易域按商户查询接口，需批次4接线（不在商户域伪造）");
        return new Overview(profile, kycRow, applications, rates, apps, stores, terminals,
                qrcodes, restrictions, qualifications, List.of(), unavailable);
    }

    private KycPO latestKyc(String tenantId, String mchNo) {
        return kycRepository.selectOne(new Query<KycPO>().eq("tenant_id", tenantId)
                .eq("mch_no", mchNo).orderByDesc("id").last("LIMIT 1"));
    }

    private long todoCount(String tenantId, String mchNo) {
        long todos = 0;
        Long applyments = applymentRepository.selectCount(new Query<ApplymentPO>()
                .eq("tenant_id", tenantId).eq("mch_no", mchNo)
                .in("status", PENDING_APPLY));
        todos += applyments == null ? 0 : applyments;
        Long pendingQual = qualificationRepository.selectCount(
                new Query<MerchantQualificationPO>().eq("tenant_id", tenantId)
                        .eq("mch_no", mchNo).eq("status", "PENDING"));
        todos += pendingQual == null ? 0 : pendingQual;
        return todos;
    }

    private Map<String, String> channelReport(MchProfilePO mch) {
        Map<String, String> result = new LinkedHashMap<>();
        for (ApplymentPO po : applymentRepository.selectList(new Query<ApplymentPO>()
                .eq("tenant_id", mch.tenantId).eq("mch_no", mch.mchNo)
                .orderByDesc("id").last("LIMIT 50"))) {
            if (po.channelCode != null) {
                result.putIfAbsent(po.channelCode, po.reportStatus);
            }
        }
        if (result.isEmpty() && mch.channelCode != null) {
            result.put(mch.channelCode, mch.reportStatus);
        }
        return result;
    }

    private String spName(String spNo) {
        if (!notBlank(spNo) || "0".equals(spNo)) {
            return null;
        }
        SpProfilePO sp = spRepository.selectOne(new Query<SpProfilePO>()
                .eq("sp_no", spNo).last("LIMIT 1"));
        return sp == null ? null : sp.spName;
    }

    private static LocalDateTime now() {
        return LocalDateTime.now();
    }

    private static boolean contains(String value, String keyword) {
        return value != null && value.toLowerCase(Locale.ROOT)
                .contains(keyword.toLowerCase(Locale.ROOT));
    }

    private static boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }
}
