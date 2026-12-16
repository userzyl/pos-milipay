package com.pay.milipay.route.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 号源分配请求（§4.10.4）。amountFen 用分，禁止小数。 */
public record SourceGrantRequest(@JsonProperty("source_no") String sourceNo,
                                 @JsonProperty("mch_no") String mchNo,
                                 @JsonProperty("tenant_id") String tenantId,
                                 @JsonProperty("scene") String scene,
                                 @JsonProperty("requested_fen") Long requestedFen) {

    public com.pay.milipay.route.service.SourceAllocationService.GrantCommand toCommand(
            String operator) {
        return new com.pay.milipay.route.service.SourceAllocationService.GrantCommand(
                sourceNo, mchNo, tenantId, scene, requestedFen == null ? 0L : requestedFen, operator);
    }
}
