package com.pay.milipay.risk.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** aml_report 持久化对象（已评审 DDL 生成）。 */
@TableName("aml_report")
public class AmlReportPO {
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

    /** report_no */
    public String reportNo;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** report_type */
    public String reportType;

    /** amount */
    public Long amount;

    /** tx_refs */
    public String txRefs;

    /** receiver */
    public String receiver;

    /** submitted_at */
    public java.time.LocalDateTime submittedAt;

    /** status */
    public String status;
}
