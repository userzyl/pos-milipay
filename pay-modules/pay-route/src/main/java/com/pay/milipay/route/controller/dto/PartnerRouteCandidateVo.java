package com.pay.milipay.route.controller.dto;

/** 服务商路由预览候选：仅号源与渠道，不含成本/权重。 */
public record PartnerRouteCandidateVo(String sourceNo, String channelCode) {
}
