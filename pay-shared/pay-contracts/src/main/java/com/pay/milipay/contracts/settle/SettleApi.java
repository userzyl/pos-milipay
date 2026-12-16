package com.pay.milipay.contracts.settle;

/**
 * 结算/记账契约。余额与流水写入口唯一属于 pay-settle。
 */
public interface SettleApi {
    String CONTRACT_VERSION = "v1";

    /**
     * 未结分账笔数（§5.5.6 注销闸3）。未结 = {@code split_order.status='PROCESSING'}。
     *
     * @param tenantId 租户
     * @param mchNo    商户；为空表示该租户全部商户
     * @return 未结笔数
     */
    long countUnsettledSplits(String tenantId, String mchNo);

    /**
     * 未发放分润笔数（§5.5.6 注销闸4）。未发放 = {@code profit_bill.status='PENDING'}。
     *
     * @param tenantId 租户
     * @param mchNo    商户；为空表示该租户全部商户
     * @return 未发放笔数
     */
    long countUnpaidProfit(String tenantId, String mchNo);

    /**
     * 未结财务事项笔数（§5.5.6 注销闸6）。
     *
     * <p>口径（P0-14 确认）：{@code payout_order} 处于 DRAFT/REVIEWED/SUBMITTED 计未结；
     * {@code settle_order} 已 CONFIRMED 但没有任何 PAID 划付也计未结。不能按
     * "settle_order 非终态"计数——它只有 CALCULATED/CONFIRMED，会永久拦截注销。</p>
     *
     * @param tenantId 租户
     * @param mchNo    商户；为空表示该租户全部商户
     * @return 未结笔数
     */
    long countUnsettledFinance(String tenantId, String mchNo);
}
