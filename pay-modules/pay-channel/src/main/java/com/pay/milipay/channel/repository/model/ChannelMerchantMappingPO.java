package com.pay.milipay.channel.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/**
 * channel_merchant_mapping（P-D1 / 裁决 1）：商户 × 渠道 × 号源映射台账。
 *
 * <p>商户级渠道身份（子商户号、子 AppID、支付宝授权令牌）只落本表；
 * 号源凭证只保留服务商级字段。密文列只写不读，对外只返回后 4 位。</p>
 */
@TableName("channel_merchant_mapping")
public class ChannelMerchantMappingPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String tenantId;
    public String mchNo;
    public String spNo;
    public String channelCode;
    public String sourceNo;
    public String channelMerchantIdCipher;
    public String channelMerchantIdHash;
    public String subAppid;
    public String authAppId;
    public String applymentId;
    public String outRequestNo;
    public String reportStatus;
    public String channelApplyState;
    public String scenesJson;
    public String appAuthTokenCipher;
    public String appRefreshTokenCipher;
    public String tokenStatus;
    public LocalDateTime tokenIssuedAt;
    public LocalDateTime tokenRefreshedAt;
    public LocalDateTime tokenReExpiresAt;
    public LocalDateTime effectiveFrom;
    public LocalDateTime expireAt;
    public String status;

    public ChannelMerchantMappingPO() {
    }
}
