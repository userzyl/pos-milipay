package com.pay.milipay.merchant.controller.partner.dto;


/** 推广员/代理启停请求；status 仅允许 ACTIVE / DISABLED。 */
public record PartnerPromoterStatusRequest(String promoterNo, String status) {
}
