package com.pay.milipay.risk.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** risk_inspection 持久化对象（已评审 DDL 生成）。 */
@TableName("risk_inspection")
public class RiskInspectionPO {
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

    /** inspect_no */
    public String inspectNo;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** inspect_type */
    public String inspectType;

    /** trigger_ref */
    public String triggerRef;

    /** result */
    public String result;

    /** findings */
    public String findings;

    /** inspector */
    public String inspector;

    /** inspected_at */
    public java.time.LocalDateTime inspectedAt;

    /** next_at */
    public java.time.LocalDateTime nextAt;
}
