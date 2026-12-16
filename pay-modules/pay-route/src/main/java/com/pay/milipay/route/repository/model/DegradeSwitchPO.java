package com.pay.milipay.route.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** degrade_switch 持久化对象（已评审 DDL 生成）。 */
@TableName("degrade_switch")
public class DegradeSwitchPO {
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

    /** switch_code */
    public String switchCode;

    /** scope_type */
    public String scopeType;

    /** scope_value */
    public String scopeValue;

    /** level */
    public String level;

    /** reason */
    public String reason;

    /** triggered_by */
    public String triggeredBy;

    /** triggered_at */
    public java.time.LocalDateTime triggeredAt;

    /** recovered_at */
    public java.time.LocalDateTime recoveredAt;

    /** recover_reason */
    public String recoverReason;

    /** auto_recover */
    public Integer autoRecover;
}
