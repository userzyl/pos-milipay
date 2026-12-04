package com.pay.milipay.contracts.identity;

/**
 * 短信频控拒绝（60 秒 1 条 / 每日 10 条）。入口层映射 429，不提示剩余次数。
 */
public class SmsThrottledException extends RuntimeException {

    public SmsThrottledException() {
        super("sms throttled", null, false, false);
    }
}
