package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * outbox_message 持久化对象（P-SP-10 档案提交审核事件载体）。
 * 与 notify 的 OutboxMessagePO 同表不同类：包名隔离避免 Spring Bean 同名冲突。
 */
@TableName("outbox_message")
public class MerchantOutboxMessagePO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    /** version */
    public Integer version;

    /** created_at */
    public java.time.LocalDateTime createdAt;

    /** updated_at */
    public java.time.LocalDateTime updatedAt;

    /** created_by */
    public String createdBy;

    /** updated_by */
    public String updatedBy;

    /** trace_id */
    public String traceId;

    /** message_no */
    public String messageNo;

    /** tenant_id */
    public String tenantId;

    /** aggregate_type */
    public String aggregateType;

    /** aggregate_id */
    public String aggregateId;

    /** event_type */
    public String eventType;

    /** payload_json */
    public String payloadJson;

    /** status */
    public String status;

    /** retry_count */
    public Integer retryCount;

    /** next_retry_at */
    public java.time.LocalDateTime nextRetryAt;

    /** published_at */
    public java.time.LocalDateTime publishedAt;

    /** last_error */
    public String lastError;
}
