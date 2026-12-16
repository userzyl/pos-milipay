package com.pay.milipay.recon.controller.dto;

/** S08：调账建单请求（金额单位分；direction=IN/OUT）。 */
public record AdjustCreateRequest(String tenantId, String bizType, String refNo, String direction,
                                  Long amount, String reasonCode) {
}
