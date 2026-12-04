package com.pay.milipay.contracts.trade;

import java.util.Optional;

/**
 * 交易只读/状态修正契约。退款、结算、通知只通过本契约读取交易状态并回写退款结果。
 */
public interface TradeQueryApi {
    String CONTRACT_VERSION = "v1";

    /** 支付单快照。金额单位分。 */
    record PaySnapshot(String payNo, String tenantId, String mchNo, String channelCode,
                       long amount, long paidAmount, String status) {
    }

    Optional<PaySnapshot> find(String tenantId, String payNo);

    /**
     * 退款成功后修正支付单状态（部分/全额），由 trade 状态机执行并写轨迹。
     *
     * @param full 是否已全额退完
     */
    void markRefunded(String tenantId, String payNo, boolean full);
}
