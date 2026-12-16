package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * direct_agreement_history 持久化对象（租户库 v18）。
 * 直连渠道签约版本台账：每次换号/换版新落一行，direct_profile 仅保留最新生效指向（§7.1.3）。
 */
@TableName("direct_agreement_history")
public class DirectAgreementHistoryPO {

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

    /** channel_code */
    public String channelCode;

    /** channel_mch_no（历史交易按此追溯） */
    public String channelMchNo;

    /** agreement_version */
    public String agreementVersion;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;

    /** expire_at */
    public java.time.LocalDateTime expireAt;

    /** operator */
    public String operator;

    /** remark */
    public String remark;
}
