package com.pay.milipay.merchant.controller.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

/**
 * 直连商户渠道接入配置视图（前端 `DmChannelConfigView` 的 snake_case 形态）。
 *
 * <p>一个直连商户可配置多个渠道（微信 / 支付宝 / 银联 / 数币…），每个渠道的字段集合
 * 由渠道自身决定，所以配置体是 `config` 键值表；密钥类字段接口只返回掩码。</p>
 */
public record DmChannelConfigView(
        @JsonProperty("mch_no") String mchNo,
        @JsonProperty("configs") List<Item> configs) {

    public record Item(
            @JsonProperty("channel_code") String channelCode,
            @JsonProperty("config_version") String configVersion,
            @JsonProperty("config") Map<String, String> config,
            @JsonProperty("ready") boolean ready,
            @JsonProperty("updated_at") String updatedAt) {
    }
}
