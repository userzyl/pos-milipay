package com.pay.milipay.adapters.dcep;

import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
import java.util.Set;

/**
 * 数字人民币适配器（§4.7 九场景 / §4.12.1 SPI 契约）。
 *
 * <p><b>当前为骨架，真实能力未实现。</b>{@link #capabilities()} 返回空集合：
 * 路由第 0 步淘汰，不进入候选集。待实现后再逐项声明。</p>
 */
public class DcepAdapter implements ChannelAdapter {

    @Override
    public String channelCode() {
        return "DCEP";
    }

    @Override
    public Set<String> capabilities() {
        return Set.of();
    }

    @Override
    public boolean ready() {
        return false;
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

    @Override
    public String probe() {
        return "NOT_SUPPORTED";
    }
}
