package com.pay.milipay.contracts.reverse;

/**
 * 退款/争议只读契约。
 */
public interface ReverseQueryApi {
    String CONTRACT_VERSION = "v1";

    /**
     * 未收敛退款笔数（§5.5.6 注销闸2）。
     *
     * <p>未收敛 = 渠道已受理但平台未拿到终态（PROCESSING/UNKNOWN），
     * 或已成功但未完成记账。终态（SUCCESS/FAILED/CLOSED）不计入。</p>
     *
     * @param tenantId 租户
     * @param mchNo    商户；为空表示该租户全部商户
     * @return 未收敛笔数；实现缺失或查询失败时由调用方按 fail-closed 处理
     */
    long countUnsettledRefunds(String tenantId, String mchNo);

    /**
     * 按号源统计未收敛退款笔数（09 §11.7 契约 / S01 号源停用前置）。
     *
     * <p>口径与 {@link #countUnsettledRefunds} 同族，只是把租户/商户维度换成号源维度：
     * 未收敛 = 渠道已受理但平台未拿到终态。{@code refund_order} 未知态按约定收敛为
     * {@code PROCESSING}（见 RefundState 注释），由查单收敛。
     * {@code pay_order.source_id} 全局唯一（下单时选中的号源），按号源统计天然覆盖
     * 其下所有商户租户的退款；{@code ownerTenantId}（号源归属租户）仅作为调用方
     * 身份语义，不参与过滤。</p>
     *
     * @param ownerTenantId 号源归属租户（来源语义，不参与过滤）
     * @param sourceNo      号源编号
     * @return 未收敛笔数；实现缺失时返回 0，调用方必须按 fail-closed 处理（闸门侧校验装配）
     */
    default long countUnfinishedRefundsBySource(String ownerTenantId, String sourceNo) {
        return 0L;
    }

    /**
     * 未结争议笔数（§5.5.6 注销闸5）。
     *
     * <p>未结 = {@code dispute_case.status} 为 OPEN/HANDLING；CLOSED 不计入。
     * 争议单没有商户列，商户维度需经支付单归属反查。</p>
     *
     * @param tenantId 租户
     * @param mchNo    商户；为空表示该租户全部商户
     * @return 未结笔数
     */
    long countOpenDisputes(String tenantId, String mchNo);
}
