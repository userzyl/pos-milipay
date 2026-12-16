package com.pay.milipay.risk.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** risk_level 持久化对象（已评审 DDL 生成）。 */
@TableName("risk_level")
public class RiskLevelPO {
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

    /** level_no */
    public String levelNo;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** level */
    public String level;

    /** changed_from */
    public String changedFrom;

    /** score */
    public Integer score;

    /** basis */
    public String basis;

    /** operator */
    public String operator;

    /** changed_at */
    public java.time.LocalDateTime changedAt;
}
