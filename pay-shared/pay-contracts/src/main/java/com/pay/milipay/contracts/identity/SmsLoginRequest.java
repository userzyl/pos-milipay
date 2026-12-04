package com.pay.milipay.contracts.identity;

/**
 * 短信登录入参（60s 频控、5 分钟有效、错 5 次作废）。
 */
public record SmsLoginRequest(String tenantCode, String mobile, String code, Entry entry) {
}
