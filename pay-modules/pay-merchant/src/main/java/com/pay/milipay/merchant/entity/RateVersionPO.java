package com.pay.milipay.merchant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** rate_version 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("rate_version")
public class RateVersionPO {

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

    /** version_no */
    public String versionNo;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** rate_bp */
    public Integer rateBp;

    /** fixed_fee */
    public Long fixedFee;

    /** cap_fee */
    public Long capFee;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;

    /** status */
    public String status;

    /** confirm_doc_ref */
    public String confirmDocRef;

    /** approved_by */
    public String approvedBy;
}
