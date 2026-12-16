package com.pay.milipay.boot.arch.fixture.service;

import com.pay.milipay.kernel.channel.ChannelState;

/**
 * ArchUnit 探针 fixture（F10 #11）：只含原 RefundServiceImpl 逃逸形态，方法名不是 channelStatus。
 * 隔离在独立类中，确保“applyChannelState 必红”不是被同类其他方法带红的假阳性。
 */
public class ApplyChannelStateProbe {

    public String applyChannelState(ChannelState state) {
        return state == ChannelState.SUCCESS ? "SUCCESS"
                : state == ChannelState.FAILED ? "FAILED" : "PROCESSING";
    }
}
