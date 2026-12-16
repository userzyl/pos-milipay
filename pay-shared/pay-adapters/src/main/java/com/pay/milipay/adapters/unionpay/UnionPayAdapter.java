package com.pay.milipay.adapters.unionpay;

import com.pay.milipay.adapters.spi.AdapterNotReadyException;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.kernel.channel.ChannelState;
import java.util.Set;

/**
 * 银联适配器（§4.11.4）。
 *
 * <p><b>当前为骨架，真实能力未实现。</b>按 §4.12.1「未实现的方法不得声明对应能力位」，
 * {@link #capabilities()} 返回空集合：路由在第 0 步即淘汰本渠道，下单前置返回
 * 「渠道未开通」而不是运行时才有 {@link AdapterNotReadyException}。</p>
 *
 * <p>待实现项（AUD-04/05/06）：{@code signMethod} / {@code accessType} / {@code frontUrl} /
 * {@code orderId} 字段完整性、消费撤销 / 退货 / 冲正三者分流与时效、加密公钥并行期轮换。</p>
 */
public class UnionPayAdapter implements ChannelAdapter {

    @Override
    public String channelCode() {
        return "UNIONPAY";
    }

    /** 空集合 = 不可用；实现补齐后逐项加回，不得先声明后实现。 */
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
