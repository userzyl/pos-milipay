package com.pay.milipay.settle.controller.dto;

public record WithdrawActionRequest(String tenantId, String withdrawNo, String reason) {
}
