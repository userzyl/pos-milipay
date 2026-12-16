package com.pay.milipay.trade.domain.statemachine;

public enum PaymentEvent {
    SUBMIT,
    CHANNEL_SUCCESS,
    CHANNEL_FAIL,
    CLOSE,
    REFUND_PARTIAL,
    REFUND_FULL
}
