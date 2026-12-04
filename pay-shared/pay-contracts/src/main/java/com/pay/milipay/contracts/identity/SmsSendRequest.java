package com.pay.milipay.contracts.identity;

/**
 * 短信发送入参（仅服务商端与商户端开放，02/06 §8.1）。
 */
public record SmsSendRequest(String tenantCode, String mobile, String scene, Entry entry) {
}
