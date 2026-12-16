package com.pay.milipay.merchant.service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 商户列表与详情聚合（§6.11.2）。
 *
 * <p>列表列：商户号、名称、归属服务商、渠道报备状态（逐渠道）、费率版本、风险等级、
 * KYC 状态、待办数、创建时间；搜索/筛选/排序按需求原文。详情一屏聚合：
 * 档案、KYC、报备、费率、应用、门店、终端、收款码、风险动作、资质、最近交易。</p>
 */
public interface MerchantListQueryService {

    /** 列表筛选条件。 */
    record Filter(String status, String keyword, String spNo, String categoryCode,
                  String riskLevel, String kycStatus, String reportStatus,
                  LocalDateTime createdFrom, LocalDateTime createdTo,
                  Boolean qualificationExpiring, Boolean hasTodo, String sortBy,
                  boolean ascending, int page, int pageSize) {
    }

    /** 列表行。 */
    record ListRow(String mchNo, String mchName, String tenantId, String spNo, String spName,
                   String entryMode, String categoryCode, String status, String riskLevel,
                   String kycStatus, String rateVersion, Integer rateBp,
                   Map<String, String> channelReportStatus, long todoCount,
                   boolean qualificationExpiring, LocalDateTime createdAt) {
    }

    record Page(List<ListRow> list, long total, boolean hasMore) {
    }

    record ProfileView(String mchNo, String mchName, String tenantId, String spNo, String entryMode,
                       String categoryCode, String status, String riskLevel, String reportStatus,
                       String contactName, String contactPhone, String address,
                       String businessHours, String remark, LocalDateTime createdAt) {
    }

    record KycRow(String kycNo, String status, String riskLevel, String legalName,
                  String legalIdTail, String contactPhoneTail, LocalDateTime nextReviewAt,
                  LocalDateTime reviewedAt) {
    }

    record RateRow(String versionNo, Integer rateBp, String status, LocalDateTime effectiveFrom,
                   String confirmDocRef) {
    }

    record SimpleRow(String no, String name, String status, String extra) {
    }

    record RestrictionRow(String dispositionNo, String scope, String scopeValue, String reason,
                          LocalDateTime deadline) {
    }

    record QualificationRow(String qualId, String qualType, String status, String certName,
                            LocalDateTime expireAt, String channelStatus) {
    }

    /** 一屏聚合；依赖未装配的区块列入 unavailable，不伪造空列表结论。 */
    record Overview(ProfileView profile, KycRow kyc, List<SimpleRow> applications,
                    List<RateRow> rates, List<SimpleRow> apps, List<SimpleRow> stores,
                    List<SimpleRow> terminals, List<SimpleRow> qrcodes,
                    List<RestrictionRow> restrictions, List<QualificationRow> qualifications,
                    List<SimpleRow> recentTrades, List<String> unavailable) {
    }

    Page page(Filter filter);

    Overview overview(String tenantId, String mchNo, String spNo);
}
