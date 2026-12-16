package com.pay.milipay.route.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 号源额度设置请求（§4.10.4 第 1090 行）。 */
public record SourceQuotaRequest(@JsonProperty("source_no") String sourceNo,
                                 @JsonProperty("total_quota_fen") Long totalQuotaFen,
                                 @JsonProperty("reserve_ratio_bp") Integer reserveRatioBp) {
}
