package com.pay.milipay.trade.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * 统一下单入参（TRD-08）。主扫只用 appId/scene；被扫补 authCode；小程序补 openId 与 payMode。
 *
 * <p>§9 拆单/合单：{@code biz_type} 取 PAY（默认）/SPLIT/MERGE，{@code biz_no} 为业务组号；
 * 合单仅直连允许，调用方必须显式传 {@code merge_capability_confirmed=true} 表示四前置已满足。</p>
 */
public record UnifiedRequest(String appId, String outTradeNo, String channelCode, String scene,
                             String subject, Long amount, String notifyUrl,
                             @JsonProperty("pay_mode") String payMode,
                             @JsonProperty("open_id") String openId,
                             @JsonProperty("auth_code") String authCode,
                             @JsonProperty("open_id_app_id") String openIdAppId,
                             @JsonProperty("biz_type") String bizType,
                             @JsonProperty("biz_no") String bizNo,
                             @JsonProperty("merge_capability_confirmed")
                             Boolean mergeCapabilityConfirmed) {

    /** 兼容既有 11 参构造：普通单笔支付。 */
    public UnifiedRequest(String appId, String outTradeNo, String channelCode, String scene,
                          String subject, Long amount, String notifyUrl, String payMode,
                          String openId, String authCode, String openIdAppId) {
        this(appId, outTradeNo, channelCode, scene, subject, amount, notifyUrl, payMode,
                openId, authCode, openIdAppId, null, null, null);
    }
}
