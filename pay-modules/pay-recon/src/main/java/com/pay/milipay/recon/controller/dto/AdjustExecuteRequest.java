package com.pay.milipay.recon.controller.dto;

/** S08：调账执行请求（必须已复核；voucherNo 由结算域过账回填，可为空占位）。 */
public record AdjustExecuteRequest(String adjustNo, String voucherNo) {
}
