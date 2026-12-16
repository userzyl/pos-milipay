package com.pay.milipay.contracts.settle;

/**
 * F04 / 裁决 9：失败×成功的"渠道入账"补记。
 *
 * <p>只写 {@code PAY_IN} 凭证，**不改变订单状态**；退款前必须调用，
 * 以通过"支付未入账不许退"与"余额不足"两道账务闸门。</p>
 */
public interface PaymentInboundApi {

    /**
     * 按渠道实收金额补记入账（幂等：ref_no=payNo + biz_type=PAY_IN）。
     *
     * @return true 表示已入账或已存在
     */
    boolean postChannelInboundForAbnormal(String tenantId, String mchNo, String payNo,
                                          long amountFen);

    String CONTRACT_VERSION = "v1";
}
