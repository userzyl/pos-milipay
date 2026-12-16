package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * merchant_qualification 持久化对象（租户库 v17，§6.12 一证一档）。
 * 证件号码只存密文与后 4 位，金额 long 分。
 */
@TableName("merchant_qualification")
public class MerchantQualificationPO {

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

    /** qual_id */
    public String qualId;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** sp_no */
    public String spNo;

    /** 资质类型（§6.12.2）：LICENSE/LEGAL_ID/BASIC_ACCOUNT/FOOD_LICENSE/ICP_EDI/SPECIAL_INDUSTRY/STORE_PHOTO */
    public String qualType;

    /** cert_name */
    public String certName;

    /** cert_no_cipher */
    public String certNoCipher;

    /** cert_no_tail */
    public String certNoTail;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;

    /** expire_at */
    public java.time.LocalDateTime expireAt;

    /** issuer */
    public String issuer;

    /** media_ref */
    public String mediaRef;

    /** status：PENDING/APPROVED/REJECTED/EXPIRED/RETIRED */
    public String status;

    /** reject_reason */
    public String rejectReason;

    /** 渠道回执状态回写（§6.12.4）：渠道侧资质状态与平台不一致时告警。 */
    public String channelStatus;

    /** 渠道状态回写时刻。 */
    public java.time.LocalDateTime channelSyncAt;

    /** 年检状态（§6.12.3）：PASSED/PENDING/OVERDUE/NOT_REQUIRED。 */
    public String annualCheck;

    /** 年检到期日（按类型配置提醒周期）。 */
    public java.time.LocalDateTime annualCheckDue;

    /** version_no */
    public Integer versionNo;

    /** channel_codes */
    public String channelCodes;

    /** remark */
    public String remark;
}
