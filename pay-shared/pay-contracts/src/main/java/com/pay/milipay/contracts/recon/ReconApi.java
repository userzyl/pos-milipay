package com.pay.milipay.contracts.recon;

/**
 * 对账只读契约。对账不得写交易状态，状态修正只能走 TradeStatusFixApi。
 *
 * <p>结算前置使用 {@link #settlementReadiness}：对账批次完成且无未处置差异、
 * 价税无未处置 FAIL，两者任一不满足即当日不出结算单（07-6 §3.2 / F-05）。</p>
 */
public interface ReconApi {

    String CONTRACT_VERSION = "v1";

    /**
     * 结算前置状态。
     *
     * @param openDiffCount     未关闭（OPEN/HANDLING）差异数
     * @param priceTaxFailCount 未处置价税异常数
     * @param batchCompleted    该账期对账批次是否已完成（MATCHED/DIFF_PENDING/CLOSED 且有完成时间）
     */
    record SettlementReadiness(long openDiffCount, long priceTaxFailCount, boolean batchCompleted) {

        public boolean ready() {
            return batchCompleted && openDiffCount == 0 && priceTaxFailCount == 0;
        }

        public String reason() {
            if (!batchCompleted) {
                return "对账批次未完成";
            }
            if (openDiffCount > 0) {
                return "存在 " + openDiffCount + " 条未处置对账差异";
            }
            if (priceTaxFailCount > 0) {
                return "存在 " + priceTaxFailCount + " 笔未处置价税异常";
            }
            return "OK";
        }
    }

    /**
     * 查询结算前置状态（按账期内的日结批次，而非月末单日）。
     *
     * @param tenantId    租户；只统计该租户的差异，避免跨租户互相阻断
     * @param period      账期 YYYYMM
     * @param channelCode 渠道；为空表示按租户全部渠道，非空只收窄该渠道批次
     */
    SettlementReadiness settlementReadiness(String tenantId, String period, String channelCode);

    /**
     * 该账期渠道对账完成日 {@code T}（§10.3 第 2756 行）。结算时点要用它算 {@code T+1}，
     * 与 {@code D1} 取较晚者。
     *
     * <p>默认返回 {@code null} 表示取不到（对账未完成或实现方未提供），
     * 结算侧据此拒绝出单，而不是退回只用 D1——后者会在渠道延迟时提前出结算单。</p>
     *
     * @param tenantId    租户
     * @param period      账期 YYYYMM
     * @param channelCode 渠道；为空表示按租户全部渠道取最晚完成日
     */
    default java.time.LocalDate reconCompletedDate(String tenantId, String period, String channelCode) {
        return null;
    }
}
