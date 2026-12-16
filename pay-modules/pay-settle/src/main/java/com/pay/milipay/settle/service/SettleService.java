package com.pay.milipay.settle.service;

import com.pay.milipay.settle.repository.model.SettleOrderPO;

public interface SettleService {

    public record CalculateCommand(String tenantId, String period, String cycle, long gross,
                                   long fee, long refundAmt, long splitAmt,
                                   long penaltyAndArrears, String mchNo, String channelCode) {

        public CalculateCommand(String tenantId, String period, String cycle, long gross,
                                long fee, long refundAmt, long splitAmt, long penaltyAndArrears) {
            this(tenantId, period, cycle, gross, fee, refundAmt, splitAmt, penaltyAndArrears, null, null);
        }

        public CalculateCommand(String tenantId, String period, String cycle, long gross,
                                long fee, long refundAmt, long splitAmt, long penaltyAndArrears,
                                String mchNo) {
            this(tenantId, period, cycle, gross, fee, refundAmt, splitAmt, penaltyAndArrears, mchNo, null);
        }
    }
    public SettleOrderPO calculate(CalculateCommand command);
    /** FIN-02：按 entry 派生金额并生成结算单；低于最低结算额拒绝。 */
    public SettleOrderPO deriveAndCalculate(String tenantId, String period, String cycle,
                                            String mchNo, String channelCode);

    /**
     * §10.3：按 D1 与 T+1 <b>较晚者</b>生成结算单。
     *
     * <p>{@code tradeDate} 取账期内最后一笔交易的交易日；{@code T} 由对账域给出。
     * 未到生效日、或对账未完成（{@code T} 为空）时拒绝出单。</p>
     *
     * @param today 当前日期（显式传入，便于测试跨日与跨节假日）
     */
    public SettleOrderPO deriveAndCalculateByTiming(String tenantId, String period, String cycle,
                                                    String mchNo, String channelCode,
                                                    java.time.LocalDate tradeDate,
                                                    java.time.LocalDate today);

    /** 账期内最后一笔交易的发生日（结算时点 D）；无交易拒绝出单。 */
    public java.time.LocalDate lastTradeDate(String tenantId, String period);

    /** F05：按商户取账期内最后交易日。 */
    public java.time.LocalDate lastTradeDate(String tenantId, String mchNo, String period);

    /** F05：待归属分录清单（mch_no='PLATFORM_UNASSIGNED'）。 */
    public java.util.List<java.util.Map<String, Object>> unassignedEntries(String tenantId, String period);

    public SettleOrderPO confirm(String tenantId, String settleNo, String confirmedBy);
    public SettleOrderPO require(String tenantId, String settleNo);
}
