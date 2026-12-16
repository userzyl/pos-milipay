package com.pay.milipay.boot.arch.fixture.service;

import com.pay.milipay.kernel.channel.ChannelState;

/**
 * ArchUnit 探针 fixture（F10 #11）：只含 enum switch 形态，验证 $SwitchMap 字节码引用可被识别。
 */
public class SwitchChannelStateProbe {

    public String mapBySwitch(ChannelState state) {
        return switch (state) {
            case SUCCESS -> "SUCCESS";
            case FAILED -> "FAILED";
            default -> "PROCESSING";
        };
    }
}
