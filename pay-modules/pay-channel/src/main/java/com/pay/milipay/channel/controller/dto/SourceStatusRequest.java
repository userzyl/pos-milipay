package com.pay.milipay.channel.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 号源状态变更请求（§4.10.2）。
 *
 * <p>{@code reason} 前端 changeSourceStatus 已传，后端必须接收并落
 * source_status_log，不得丢弃（状态流转要回答"为什么改"）。</p>
 */
public record SourceStatusRequest(@JsonProperty("source_no") String sourceNo,
                                  @JsonProperty("status") String status,
                                  @JsonProperty("reason") String reason) {

    /** 兼容只传号源与状态的旧调用。 */
    public SourceStatusRequest(String sourceNo, String status) {
        this(sourceNo, status, null);
    }
}
