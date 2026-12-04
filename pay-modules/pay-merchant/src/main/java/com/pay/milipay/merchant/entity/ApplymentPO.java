package com.pay.milipay.merchant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** applyment 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("applyment")
public class ApplymentPO {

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

    /** apply_no */
    public String applyNo;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** sp_no */
    public String spNo;

    /** entry_mode */
    public String entryMode;

    /** entry_mode_evid */
    public String entryModeEvid;

    /** step */
    public String step;

    /** report_status */
    public String reportStatus;

    /** supplement_cnt */
    public Integer supplementCnt;

    /** status */
    public String status;

    /** submitted_at */
    public java.time.LocalDateTime submittedAt;

    /** approved_at */
    public java.time.LocalDateTime approvedAt;

    /** channel_reject_reason */
    public String channelRejectReason;

    /** platform_explain */
    public String platformExplain;

    /** reject_reason */
    public String rejectReason;

    /** operator */
    public String operator;
}
