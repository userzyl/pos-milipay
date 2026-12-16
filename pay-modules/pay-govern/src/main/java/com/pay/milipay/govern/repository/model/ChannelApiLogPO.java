package com.pay.milipay.govern.repository.model;
import com.baomidou.mybatisplus.annotation.*; import java.time.*;

/**
 * channel_api_log（V103 / S09 / §15.6.1）：渠道交互日志——下单/查单/退款/回调的
 * 请求与响应<b>脱敏快照</b>（§4.11.1），不落密钥与报文原文；只增不改。
 */
@TableName("channel_api_log")
public class ChannelApiLogPO {
 @TableId(value="id",type=IdType.AUTO) public Long id; public Integer version;
 public LocalDateTime createdAt; public LocalDateTime updatedAt; public String createdBy; public String updatedBy; public String traceId;
 public String channelCode; public String direction; public String api; public Integer costMs;
 public Integer success; public String resultCode; public String refNo; public String snapshotJson;
 // V20261213300000：资金类检索字段（§15.6.2）；旧行允许为空
 public String tenantId; public String mchNo; public String spNo; public String bizNo;
 public String outTradeNo; public String refundNo; public String settleNo; public String sourceNo;
 public Long amount; public Integer fundAction; public String triggerType; public String channelStatus;
 public String clientIp; public String requestDigest; public String responseDigest; public String payloadRef;
}
