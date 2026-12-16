package com.pay.milipay.contracts.trade;

import java.util.Optional;

/**
 * F04：异常单系统退款前置校验契约。
 *
 * <p>系统退款只能由异常池 {@code resolution=REFUND_PENDING} 且渠道实收金额大于 0 的单据触发；
 * 退款服务不得仅凭调用方传入的金额就发起资金动作。</p>
 */
public interface AbnormalRefundApi {

    String CONTRACT_VERSION = "v1";

    record AbnormalRefundState(String tenantId, String payNo, String poolType,
                               String resolution, Long channelAmountFen) {
    }

    /** 该支付单当前是否处于"待退款"处置；不存在返回空。 */
    Optional<AbnormalRefundState> pendingRefund(String tenantId, String payNo);
}
