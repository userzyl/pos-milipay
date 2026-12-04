package com.pay.milipay.notify.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

/** outbox_message（26 V1）：通知只出不进，事件先落 Outbox。 */
@TableName("outbox_message")
public class OutboxMessagePO {
    @TableId(value="id", type=IdType.AUTO)
    public Long id;
    public Integer version;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String messageNo;
    public String tenantId;
    public String aggregateType;
    public String aggregateId;
    public String eventType;
    public String payloadJson;
    public String status;
    public Integer retryCount;
    public LocalDateTime nextRetryAt;
    public LocalDateTime publishedAt;
    public String lastError;
}
