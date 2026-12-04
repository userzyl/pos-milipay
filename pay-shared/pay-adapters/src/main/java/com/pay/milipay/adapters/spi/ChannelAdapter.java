package com.pay.milipay.adapters.spi;

import com.pay.milipay.kernel.channel.ChannelState;
import java.util.Set;

/**
 * 渠道适配器 SPI。无状态，不持有租户/号源上下文，全部经 Request 传入。
 */
public interface ChannelAdapter {

    String channelCode();

    /**
     * 适配器是否具备发起真实请求的条件。simulation 模式恒为 true；
     * sandbox/prod 缺证书、密钥或商户号时为 false，trade 在落单前拒绝，避免产生无法支付的订单。
     */
    default boolean ready() {
        return true;
    }

    /** 只读连通性探测（不产生资金动作）。返回可对外展示的状态摘要，不含密钥。 */
    default String probe() {
        return "NOT_SUPPORTED";
    }

    Set<String> capabilities();

    ChannelState pay(PayCommand command);

    ChannelState query(QueryCommand command);

    ChannelState refund(RefundCommand command);

    ChannelState close(CloseCommand command);

    record PayCommand(String tenantId, String payNo, long amountFen, String currency,
                      String scene, String sourceId, String notifyUrl) {
    }

    record QueryCommand(String tenantId, String payNo, String channelOrderNo, long amountFen) {
    }

    record RefundCommand(String tenantId, String refundNo, String payNo,
                         long refundAmountFen, long totalAmountFen, String reason) {
    }

    record CloseCommand(String tenantId, String payNo, String channelOrderNo) {
    }

    record SplitCommand(String tenantId, String splitNo, String payNo, String receiverNo,
                        long amountFen) {
    }

    /** 渠道分账；未实现的适配器返回 UNKNOWN，不判成功。 */
    default ChannelState split(SplitCommand command) {
        return ChannelState.UNKNOWN;
    }

    /** 渠道分账回退；未实现返回 UNKNOWN，不判成功。 */
    default ChannelState splitReverse(SplitCommand command) {
        return ChannelState.UNKNOWN;
    }
}
