package com.pay.milipay.risk.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** risk_rule 持久化对象（已评审 DDL 生成）。 */
@TableName("risk_rule")
public class RiskRulePO {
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

    /** rule_no */
    public String ruleNo;

    /** rule_version */
    public String ruleVersion;

    /** rule_type */
    public String ruleType;

    /** dimension */
    public String dimension;

    /** condition_json */
    public String conditionJson;

    /** action */
    public String action;

    /** priority */
    public Integer priority;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;

    /** status */
    public String status;
}
