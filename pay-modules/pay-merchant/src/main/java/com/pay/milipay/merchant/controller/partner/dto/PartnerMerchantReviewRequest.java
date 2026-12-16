package com.pay.milipay.merchant.controller.partner.dto;


/**
 * 服务商审核进件请求。
 *
 * @param applyNo  进件单号（必填）
 * @param decision APPROVE 通过 / REJECT 驳回（必填）
 * @param reason   平台解释（可选，写入 platform_explain）
 */
public record PartnerMerchantReviewRequest(String applyNo, String decision, String reason) {
}
