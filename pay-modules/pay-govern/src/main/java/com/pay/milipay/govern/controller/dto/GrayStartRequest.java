package com.pay.milipay.govern.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/** 发起灰度请求（§8.4）。previous_release_no 必填：回退目标在发起时就定下来。 */
public record GrayStartRequest(@JsonProperty("rule_code") String ruleCode,
                               @JsonProperty("sp_no") String spNo,
                               @JsonProperty("previous_release_no") String previousReleaseNo) {
}
