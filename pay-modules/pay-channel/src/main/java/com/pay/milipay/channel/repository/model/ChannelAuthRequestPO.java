package com.pay.milipay.channel.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** channel_auth_request（F15 阶段 2）：支付宝授权请求；授权码密文一次有效。 */
@TableName("channel_auth_request")
public class ChannelAuthRequestPO {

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
    public String authRequestNo;
    public String redirectUri;
    public String status;
    public LocalDateTime expireAt;
    public String appAuthCodeCipher;
}
