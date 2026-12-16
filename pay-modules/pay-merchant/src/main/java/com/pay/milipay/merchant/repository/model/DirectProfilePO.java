package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** direct_profile 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("direct_profile")
public class DirectProfilePO {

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

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** settle_mode */
    public String settleMode;

    /** account_ref_masked */
    public String accountRefMasked;

    /** channel_code */
    public String channelCode;

    /** channel_mch_no */
    public String channelMchNo;

    /** agreement_version */
    public String agreementVersion;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;

    /** expire_at */
    public java.time.LocalDateTime expireAt;

    /** combine_pay_enabled */
    public Integer combinePayEnabled;

    /** capabilities */
    public String capabilities;
}
