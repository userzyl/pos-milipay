package com.pay.milipay.adapters.spi;

import com.pay.milipay.kernel.channel.ChannelState;
import java.util.Set;

/**
 * 渠道适配器 SPI。无状态，不持有租户/号源上下文，全部经 Request 传入。
 */
public interface ChannelAdapter {

    String channelCode();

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
}
