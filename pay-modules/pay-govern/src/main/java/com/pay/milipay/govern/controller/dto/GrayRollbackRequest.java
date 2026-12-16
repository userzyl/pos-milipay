package com.pay.milipay.govern.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 灰度回退请求（§8.4 一键回退）。 */
public record GrayRollbackRequest(@JsonProperty("release_no") String releaseNo,
                                  @JsonProperty("reason") String reason) {
}
