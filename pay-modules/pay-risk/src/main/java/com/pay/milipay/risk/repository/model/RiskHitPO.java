package com.pay.milipay.risk.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** risk_hit 持久化对象（已评审 DDL 生成）。 */
@TableName("risk_hit")
public class RiskHitPO {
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

    /** hit_no */
    public String hitNo;

    /** pay_no */
    public String payNo;

    /** tenant_id */
    public String tenantId;

    /** rule_no */
    public String ruleNo;

    /** rule_version */
    public String ruleVersion;

    /** hit_value */
    public String hitValue;

    /** action_taken */
    public String actionTaken;

    /** released */
    public Integer released;

    /** released_by */
    public String releasedBy;

    /** release_reason */
    public String releaseReason;

    /** hit_at */
    public java.time.LocalDateTime hitAt;
}
