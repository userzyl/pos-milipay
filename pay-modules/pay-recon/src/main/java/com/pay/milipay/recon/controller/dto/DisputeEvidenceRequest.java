package com.pay.milipay.recon.controller.dto;

/** S08：争议举证请求。 */
public record DisputeEvidenceRequest(String tenantId, String caseNo, String evidenceRef) {
}
