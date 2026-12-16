package com.pay.milipay.trade.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** callback_record（26 T-41）：验签失败也留痕，不落报文正文。 */
@TableName("callback_record")
public class CallbackRecordPO {
    @TableId(value="id", type=IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String callbackNo;
    public String tenantId;
    public String channelCode;
    public String payNo;
    // V20261213300000：回调日志检索字段（§15.6.1）
    public String notifyId;
    public String outTradeNo;
    public String channelTradeNo;
    public Long amount;
    public String sourceNo;
    public String clientIp;
    public Integer costMs;
    public String rawRef;
    public String signature;
    public String verifyResult;
    public String processResult;
    public String failReason;
    public Integer retryCount;
    public LocalDateTime receivedAt;
    public LocalDateTime processedAt;
}
