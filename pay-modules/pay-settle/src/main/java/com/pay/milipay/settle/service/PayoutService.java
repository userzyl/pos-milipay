package com.pay.milipay.settle.service;

import com.pay.milipay.settle.repository.model.PayoutOrderPO;

public interface PayoutService {

    public PayoutOrderPO create(String tenantId, String settleNo, long amount, String payeeAccountNo, String createdBy);
    public PayoutOrderPO create(String tenantId, String settleNo, long amount, String payeeAccountNo, String createdBy, String mchNo, String accountNo);
    /** §10.7：登记收款户名，作为回单七要素比对基准。 */
    public PayoutOrderPO create(String tenantId, String settleNo, long amount, String payeeAccountNo,
                                String createdBy, String mchNo, String accountNo, String payeeName);
    public PayoutOrderPO review(String tenantId, String payoutNo, String reviewer1, String reviewer2, String reviewer1Role, String reviewer2Role);
    public PayoutOrderPO submit(String tenantId, String payoutNo);
    public PayoutOrderPO markFailed(String tenantId, String payoutNo, String reason);
    public PayoutOrderPO markPaid(String tenantId, String payoutNo);
    public PayoutOrderPO require(String tenantId, String payoutNo);
    PayoutOrderPO markReturned(String tenantId, String payoutNo, String reason);
    com.pay.milipay.settle.repository.model.PayoutReceiptPO recordReceipt(String tenantId,
                                                                          String payoutNo,
                                                                          String remark);
    com.pay.milipay.settle.repository.model.PayoutReceiptPO matchReceipt(String tenantId,
                                                                         String payoutNo,
                                                                         boolean matched,
                                                                         String remark);

    /** §10.7 回单七要素：逐项比对后才允许置已划付；不一致写 mismatch_fields 并告警。 */
    record ReceiptCheck(String receiptNo, String instructionNo, Long receiptAmount,
                        String payeeName, String payeeAccountNoMask, String receiptStatus,
                        String institutionSerialNo, java.time.LocalDateTime receiptTime) {
    }

    com.pay.milipay.settle.repository.model.PayoutReceiptPO matchReceipt(
            String tenantId, String payoutNo, ReceiptCheck check, String remark);
}
