package com.pay.milipay.risk.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** legal_hold 持久化对象（已评审 DDL 生成）。 */
@TableName("legal_hold")
public class LegalHoldPO {
    @TableId(value="id", type=IdType.AUTO)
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

    /** hold_no */
    public String holdNo;

    /** tenant_id */
    public String tenantId;

    /** scope_type */
    public String scopeType;

    /** scope_ref */
    public String scopeRef;

    /** block_targets */
    public String blockTargets;

    /** reason */
    public String reason;

    /** authority */
    public String authority;

    /** doc_ref */
    public String docRef;

    /** registered_at */
    public java.time.LocalDateTime registeredAt;

    /** released_at */
    public java.time.LocalDateTime releasedAt;

    /** approver */
    public String approver;

    /** status */
    public String status;
}
