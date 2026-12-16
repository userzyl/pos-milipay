package com.pay.milipay.trade.controller.dto;

/**
 * 异常池人工处置请求。
 *
 * @param disposition KEEP_PAID / WRITE_OFF / REFUND_PENDING
 */
public record DisposeAbnormalRequest(String tenantId, String payNo, String poolType,
                                     String disposition, String reasonCode) {
}
