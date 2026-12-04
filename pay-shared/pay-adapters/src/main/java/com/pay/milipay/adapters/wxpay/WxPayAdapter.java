package com.pay.milipay.adapters.wxpay;

import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
import java.util.Set;

/**
 * 微信适配器骨架。签名/报文/六态映射在 P2 按 02/15 契约补齐。
 */
public class WxPayAdapter implements ChannelAdapter {

    @Override
    public String channelCode() {
        return "WXPAY";
    }

    @Override
    public Set<String> capabilities() {
        return Set.of("SUPPORT_REFUND", "SUPPORT_CLOSE", "SUPPORT_SPLIT", "SUPPORT_NOTIFY");
    }

    @Override
    public ChannelState pay(PayCommand command) {
        throw new AdapterNotReadyException(channelCode());
    }

    @Override
    public ChannelState query(QueryCommand command) {
        throw new AdapterNotReadyException(channelCode());
    }

    @Override
    public ChannelState refund(RefundCommand command) {
        throw new AdapterNotReadyException(channelCode());
    }

    @Override
    public ChannelState close(CloseCommand command) {
        throw new AdapterNotReadyException(channelCode());
    }
}
