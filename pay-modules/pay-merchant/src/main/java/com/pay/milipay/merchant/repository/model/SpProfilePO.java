package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** sp_profile 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("sp_profile")
public class SpProfilePO {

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

    /** sp_no */
    public String spNo;

    /** tenant_id */
    public String tenantId;

    /** sp_name */
    public String spName;

    /** subject_type */
    public String subjectType;

    /** license_no */
    public String licenseNo;

    /** legal_person */
    public String legalPerson;

    /** contact_mobile_mask */
    public String contactMobileMask;

    /** agent_level */
    public Integer agentLevel;

    /** parent_sp_no */
    public String parentSpNo;

    /** status */
    public String status;

    /** contracted_at */
    public java.time.LocalDateTime contractedAt;

    /** guarantee_amount */
    public Long guaranteeAmount;
}
