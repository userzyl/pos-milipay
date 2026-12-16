package com.pay.milipay.risk.domain.policy;

/**
 * 风险等级联动策略（01/19 §5.2）。
 *
 * <p>HIGH 结算 T+7 而非“不结算”，禁止新增分账接收方但存量关系不变，处置需双人复核；
 * MID 账期与 LOW 一致、巡检更密、大额转人工。</p>
 *
 * @param settlementDays    结算账期（自然日）
 * @param inspectionMonths  定期巡检/复评周期（月）
 * @param allowNewReceiver  是否允许新增分账接收方
 * @param dualReview        处置是否必须双人复核
 * @param largeAmountReview 大额交易是否强制转人工
 */
public record RiskPolicy(int settlementDays, int inspectionMonths, boolean allowNewReceiver,
                         boolean dualReview, boolean largeAmountReview) {
}
