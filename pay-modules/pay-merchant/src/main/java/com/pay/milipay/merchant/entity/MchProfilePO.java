package com.pay.milipay.merchant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** mch_profile 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("mch_profile")
public class MchProfilePO {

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

    /** mch_no */
    public String mchNo;

    /** tenant_id */
    public String tenantId;

    /** mch_name */
    public String mchName;

    /** sp_no */
    public String spNo;

    /** category_code */
    public String categoryCode;

    /** entry_mode */
    public String entryMode;

    /** channel_code */
    public String channelCode;

    /** source_no */
    public String sourceNo;

    /** report_status */
    public String reportStatus;

    /** risk_level */
    public String riskLevel;

    /** status */
    public String status;

    /** settled_at */
    public java.time.LocalDateTime settledAt;

    /** canceled_at */
    public java.time.LocalDateTime canceledAt;
}
