package com.pay.milipay.route.service;

import java.util.List;

/**
 * 号源分配管理（§4.10.4 第 1081–1094 行）。
 *
 * <p>分配是<b>授权关系</b>不是字段拷贝，因此有独立的分配/回收入口与独立审计，
 * 而不是在号源表上改一个"归属商户"字段。</p>
 */
public interface SourceAllocationService {

    /** 分配视图（两视角之一：按号源看已分给哪些商户）。 */
    record AllocationView(String sourceNo, String mchNo, String tenantId, String scene,
                          long allocatedFen, long usedFen, String status,
                          String grantedBy, java.time.LocalDateTime grantedAt,
                          java.time.LocalDateTime revokedAt, String revokeReason,
                          String reuseHint) {

        /** 兼容既有 11 参调用。 */
        public AllocationView(String sourceNo, String mchNo, String tenantId, String scene,
                              long allocatedFen, long usedFen, String status, String grantedBy,
                              java.time.LocalDateTime grantedAt,
                              java.time.LocalDateTime revokedAt, String revokeReason) {
            this(sourceNo, mchNo, tenantId, scene, allocatedFen, usedFen, status, grantedBy,
                    grantedAt, revokedAt, revokeReason, null);
        }
    }

    /**
     * P-SP-13 服务商视角：本服务商名下号源 + 分配额度。
     * 不含成本、凭证、路由规则（§4.3、§3.8）。
     */
    record PartnerSourceAllocationView(String sourceNo, String sourceName, String channelCode,
                                       String status, long allocatedFen, long usedFen,
                                       long allocatedMerchantCount, long remainingFen) {
    }

    /** 额度视图（第 1090 行要求展示"已分配 / 可分配 / 本次申请"）。 */
    record QuotaView(String sourceNo, long totalQuotaFen, int reserveRatioBp,
                     long allocatableFen, long allocatedFen, long remainingFen) {
    }

    /**
     * 分配额度（第 1083/1088/1089/1090 行）。
     *
     * @param command 分配指令
     * @return 落库后的分配视图
     */
    AllocationView grant(GrantCommand command);

    /**
     * 回收额度（第 1091 行）：先查在途，有在途拒绝并给出笔数与金额。
     *
     * @param sourceNo 号源
     * @param mchNo    商户
     * @param scene    场景；空表示不限
     * @param reason   回收原因
     * @return 回收后的分配视图
     */
    AllocationView revoke(String sourceNo, String mchNo, String scene, String reason);

    /** 按号源列出分配（视角一）。 */
    List<AllocationView> bySource(String sourceNo);

    /** 按商户列出分配（视角二）。 */
    List<AllocationView> byMerchant(String tenantId, String mchNo);

    /** P-SP-13 服务商视角：本人名下号源与分配额度（无成本/凭证）。 */
    List<PartnerSourceAllocationView> partnerView(String ownerTenantId);

    /** 号源额度视图。 */
    QuotaView quota(String sourceNo);

    /** 设置号源总额度与机动比例（第 1090 行）。 */
    QuotaView saveQuota(String sourceNo, long totalQuotaFen, Integer reserveRatioBp);

    /** 分配指令。 */
    record GrantCommand(String sourceNo, String mchNo, String tenantId, String scene,
                        long requestedFen, String operator) {
    }
}
