package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** profit_rule 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("profit_rule")
public class ProfitRulePO {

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

    /** rule_no */
    public String ruleNo;

    /** tenant_id */
    public String tenantId;

    /** sp_no */
    public String spNo;

    /** level */
    public Integer level;

    /** base_type */
    public String baseType;

    /** rate_bp */
    public Integer rateBp;

    /** cap_bp */
    public Integer capBp;

    /** rule_version */
    public String ruleVersion;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;

    /** status */
    public String status;
}
