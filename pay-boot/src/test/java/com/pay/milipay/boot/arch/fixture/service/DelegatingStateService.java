package com.pay.milipay.boot.arch.fixture.service;

import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.reverse.domain.statemachine.RefundStateMachine;

/**
 * ArchUnit 探针 fixture（F10 #11 合法形态）：service 只把 ChannelState 转调 statemachine，
 * 不读取枚举常量、不做 switch，规则不得误伤。
 */
public class DelegatingStateService {

    public String channelStatus(ChannelState state) {
        return RefundStateMachine.channelStatus(state);
    }

    public String applyChannelState(ChannelState state) {
        return RefundStateMachine.channelStatus(state);
    }
}
