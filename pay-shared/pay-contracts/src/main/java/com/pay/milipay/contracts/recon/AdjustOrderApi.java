package com.pay.milipay.contracts.recon;

/**
 * 调账单契约（FIN-10 / 26 T-60、18T §228）：手工过账前必须校验调账单已完成双人复核，
 * 过账成功后回写 EXECUTED / executed_at / voucher_no。
 */
public interface AdjustOrderApi {

    String CONTRACT_VERSION = "v1";

    record AdjustSnapshot(String adjustNo, String tenantId, String status, long amount,
                          String reasonCode, String reviewer1, String reviewer2, String voucherNo) {
    }

    /** 校验调账单已双人复核（status=REVIEWED 且 reviewer1/reviewer2 齐全且不同）。 */
    AdjustSnapshot requireReviewed(String adjustNo);

    /** 记账成功回写执行状态与凭证号。 */
    AdjustSnapshot markExecuted(String adjustNo, String voucherNo);
}
