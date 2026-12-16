package com.pay.milipay.recon.controller.dto;

/** S08：争议建案请求。caseType=COMPLAINT/CHARGEBACK/FREEZE/REGULATOR。 */
public record DisputeCreateRequest(String tenantId, String caseType, String payNo, String sourceRef) {
}
