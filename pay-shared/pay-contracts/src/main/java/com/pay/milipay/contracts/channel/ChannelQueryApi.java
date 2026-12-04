package com.pay.milipay.contracts.channel;

/**
 * 渠道/号源只读契约。merchant、route 只能经由本接口读取渠道能力，禁止直查渠道表。
 */
public interface ChannelQueryApi {
    String CONTRACT_VERSION = "v1";
}
