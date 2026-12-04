package com.pay.milipay.adapters.dcep;

import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
import java.util.Set;

public class DcepAdapter implements ChannelAdapter {

    @Override
    public String channelCode() {
        return "DCEP";
    }

    @Override
    public Set<String> capabilities() {
        return Set.of("SUPPORT_REFUND", "SUPPORT_NOTIFY");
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
