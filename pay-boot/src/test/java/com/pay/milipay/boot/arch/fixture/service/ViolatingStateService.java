package com.pay.milipay.boot.arch.fixture.service;

import com.pay.milipay.kernel.channel.ChannelState;

/**
 * ArchUnit 探针 fixture（F10 #11/#18 基础形态）：channelStatus 状态映射 + splitTail 尾差命名。
 */
public class ViolatingStateService {

    public String channelStatus(ChannelState state) {
        return state == ChannelState.SUCCESS ? "SUCCESS" : "FAILED";
    }

    public void splitTail() {
        // fixture only
    }
}
