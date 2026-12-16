package com.pay.milipay.govern.controller.dto;

public record TradeExportRequest(String tenantId, String status, String mchNo, String payNo) {
}
