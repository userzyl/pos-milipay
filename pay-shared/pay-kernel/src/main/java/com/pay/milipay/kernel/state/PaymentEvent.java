package com.pay.milipay.kernel.state;

public enum PaymentEvent {
    SUBMIT,
    CHANNEL_SUCCESS,
    CHANNEL_FAIL,
    CLOSE,
    REFUND_PARTIAL,
    REFUND_FULL
}
