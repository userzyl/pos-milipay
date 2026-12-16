package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** rate_confirm_doc 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("rate_confirm_doc")
public class RateConfirmDocPO {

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

    /** doc_ref */
    public String docRef;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** effective_at */
    public java.time.LocalDateTime effectiveAt;

    /** status */
    public String status;
}
