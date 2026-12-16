package com.pay.milipay.merchant.controller.partner.dto;


/** 推广员新增请求；邀请码由服务端生成，保证租户内唯一。 */
public record PartnerPromoterCreateRequest(String name) {
}
