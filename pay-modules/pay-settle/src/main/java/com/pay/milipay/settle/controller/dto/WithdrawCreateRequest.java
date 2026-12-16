package com.pay.milipay.settle.controller.dto;

public record WithdrawCreateRequest(String tenantId, String mchNo, Long amount, String accountNo) {
}
