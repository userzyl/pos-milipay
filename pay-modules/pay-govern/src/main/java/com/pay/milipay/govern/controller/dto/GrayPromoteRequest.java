package com.pay.milipay.govern.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 灰度放量请求（§8.4）。stage_bp 必须是下一档，不允许跳档。 */
public record GrayPromoteRequest(@JsonProperty("release_no") String releaseNo,
                                 @JsonProperty("stage_bp") Integer stageBp) {
}
