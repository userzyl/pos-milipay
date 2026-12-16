package com.pay.milipay.settle.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * S07：划付回单登记/核对请求。
 *
 * <p>§10.7：核对时必须逐项提交七要素（指令号/金额/收款户名/账号/状态/机构流水号/时间），
 * 全部一致才允许置已划付；不一致进异常并告警。旧客户端只传 {@code matched} 时按兼容模式处理。</p>
 */
public record PayoutReceiptRequest(
        @JsonProperty("tenant_id") String tenantId,
        @JsonProperty("payout_no") String payoutNo,
        @JsonProperty("matched") Boolean matched,
        @JsonProperty("remark") String remark,
        @JsonProperty("receipt_no") String receiptNo,
        @JsonProperty("instruction_no") String instructionNo,
        @JsonProperty("receipt_amount") Long receiptAmount,
        @JsonProperty("payee_name") String payeeName,
        @JsonProperty("payee_account_no") String payeeAccountNo,
        @JsonProperty("receipt_status") String receiptStatus,
        @JsonProperty("institution_serial_no") String institutionSerialNo,
        @JsonProperty("receipt_time") java.time.LocalDateTime receiptTime) {

    /** 兼容旧 4 参调用。 */
    public PayoutReceiptRequest(String tenantId, String payoutNo, Boolean matched, String remark) {
        this(tenantId, payoutNo, matched, remark, null, null, null, null, null, null, null, null);
    }
}
