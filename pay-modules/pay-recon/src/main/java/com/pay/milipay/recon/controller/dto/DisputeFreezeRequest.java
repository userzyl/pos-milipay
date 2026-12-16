package com.pay.milipay.recon.controller.dto;

/** S08：争议冻结请求（mchNo 可空，服务端按支付单反查）。 */
public record DisputeFreezeRequest(String tenantId, String caseNo, String mchNo, Long amountFen) {
}
