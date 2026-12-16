package com.pay.milipay.route.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 号源回收请求（§4.10.4 第 1091 行）。 */
public record SourceRevokeRequest(@JsonProperty("source_no") String sourceNo,
                                  @JsonProperty("mch_no") String mchNo,
                                  @JsonProperty("scene") String scene,
                                  @JsonProperty("reason") String reason) {
}
