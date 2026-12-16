package com.pay.milipay.notify.repository.model;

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
    /** 下游消费完成时刻；为空表示尚未被账务等消费者处理。 */
    public LocalDateTime consumedAt;
    /** 消费者标识，便于排障定位。 */
    public String consumer;
}
