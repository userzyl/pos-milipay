package com.pay.milipay.recon.controller.dto;

/** S08：争议裁定请求（win=true 释放冻结；false 生成调账扣款单走双人复核）。 */
public record DisputeAdjudicateRequest(String tenantId, String caseNo, Boolean win,
                                       String conclusion) {
}
