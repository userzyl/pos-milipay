package com.pay.milipay.risk.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** risk_list 持久化对象（已评审 DDL 生成）。 */
@TableName("risk_list")
public class RiskListPO {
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

    /** list_no */
    public String listNo;

    /** list_type */
    public String listType;

    /** object_type */
    public String objectType;

    /** object_hash */
    public String objectHash;

    /** object_mask */
    public String objectMask;

    /** scope */
    public String scope;

    /** tenant_id */
    public String tenantId;

    /** source */
    public String source;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;

    /** expire_at */
    public java.time.LocalDateTime expireAt;

    /** status */
    public String status;
}
