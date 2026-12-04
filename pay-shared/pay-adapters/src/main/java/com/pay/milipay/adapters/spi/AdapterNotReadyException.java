package com.pay.milipay.adapters.spi;

/**
 * 适配器尚未实现。P2 渠道契约冻结前只允许骨架。
 */
public class AdapterNotReadyException extends UnsupportedOperationException {

    public AdapterNotReadyException(String channelCode) {
        super("adapter not implemented: " + channelCode + " (P2)");
    }
}
