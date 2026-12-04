package com.pay.milipay.common.error;

/**
 * 失败响应的客户端建议动作。取值以 02/12 §8.6 为准，未知动作降级为 {@link #NONE}。
 */
public enum ErrorAction {
    RETRY,
    SWITCH_PAYMENT_METHOD,
    CONTACT_SUPPORT,
    NONE
}
