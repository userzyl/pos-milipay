package com.pay.milipay.settle.controller.dto;

/** 分账接收方授权状态变更请求：authStatus 仅允许 AUTHORIZED / REVOKED。 */
public record SplitReceiverAuthRequest(String tenantId, String receiverNo, String authStatus, String authRef) {
}
