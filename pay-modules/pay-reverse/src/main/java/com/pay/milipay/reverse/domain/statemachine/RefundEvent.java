package com.pay.milipay.reverse.domain.statemachine;

public enum RefundEvent {
    APPROVE,
    REJECT,
    ACCEPT,
    CHANNEL_SUCCESS,
    CHANNEL_FAIL,
    CLOSE,
    CANCEL
}
