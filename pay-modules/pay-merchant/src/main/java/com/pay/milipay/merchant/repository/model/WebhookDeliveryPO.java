package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** webhook_delivery 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("webhook_delivery")
public class WebhookDeliveryPO {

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

    /** delivery_no */
    public String deliveryNo;

    /** endpoint_no */
    public String endpointNo;

    /** tenant_id */
    public String tenantId;

    /** event_type */
    public String eventType;

    /** ref_no */
    public String refNo;

    /** attempt */
    public Integer attempt;

    /** status */
    public String status;

    /** next_at */
    public java.time.LocalDateTime nextAt;

    /** http_status */
    public Integer httpStatus;

    /** cost_ms */
    public Integer costMs;

    /** fail_reason */
    public String failReason;
}
