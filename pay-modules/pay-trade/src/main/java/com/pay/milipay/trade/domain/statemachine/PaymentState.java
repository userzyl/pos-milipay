package com.pay.milipay.trade.domain.statemachine;

/**
 * 支付单状态（02/13 §5 #8）。部分退款/全额退款是成功态的叠加，不是回到处理中。
 */
public enum PaymentState {
    INIT,
    PAYING,
    SUCCESS,
    FAILED,
    CLOSED,
    PARTIAL_REFUNDED,
    REFUNDED;

    public boolean terminal() {
        return this == FAILED || this == CLOSED || this == REFUNDED;
    }
}
