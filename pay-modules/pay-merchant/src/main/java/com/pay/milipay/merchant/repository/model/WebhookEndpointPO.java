package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** webhook_endpoint 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("webhook_endpoint")
public class WebhookEndpointPO {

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

    /** endpoint_no */
    public String endpointNo;

    /** tenant_id */
    public String tenantId;

    /** app_id */
    public String appId;

    /** url */
    public String url;

    /** event_types */
    public String eventTypes;

    /** sign_type */
    public String signType;

    /** secret_tail */
    public String secretTail;

    /** retry_policy */
    public String retryPolicy;

    /** status */
    public String status;
}
