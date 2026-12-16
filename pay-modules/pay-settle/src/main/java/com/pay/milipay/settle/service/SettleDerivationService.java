package com.pay.milipay.settle.service;

/**
 * FIN-02：结算金额由账本 entry 派生，服务端不再接收金额入参。
 */
public interface SettleDerivationService {

    record Derived(long gross, long fee, long refundAmt, long splitAmt, long penaltyAndArrears) {
    }

    /** 按租户 + 账期（yyyyMM 或 yyyyMMdd）汇总 entry；mchNo 为空表示不按商户过滤。 */
    Derived derive(String tenantId, String mchNo, String period);

    /** 兼容旧调用：不按商户过滤。 */
    default Derived derive(String tenantId, String period) {
        return derive(tenantId, null, period);
    }

    /**
     * 账期内最后一笔交易的发生日（§10.3 结算时点 D）。
     *
     * @param tenantId 租户
     * @param mchNo    商户；为空表示不按商户过滤
     * @param period   账期 yyyyMM 或 yyyyMMdd
     * @return 最后交易日；账期内无交易时抛 ILLEGAL_STATE_TRANSITION，不得默认今天
     */
    java.time.LocalDate lastTradeDate(String tenantId, String mchNo, String period);

    /** 兼容旧调用：不按商户过滤。 */
    default java.time.LocalDate lastTradeDate(String tenantId, String period) {
        return lastTradeDate(tenantId, null, period);
    }

    /** F05：账期内无法归属到商户的分录（财务认领清单）。 */
    java.util.List<java.util.Map<String, Object>> unassigned(String tenantId, String period);
}
