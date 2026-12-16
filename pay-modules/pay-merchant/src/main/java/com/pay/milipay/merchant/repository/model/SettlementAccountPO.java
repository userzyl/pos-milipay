package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** settlement_account 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("settlement_account")
public class SettlementAccountPO {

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

    /** account_id */
    public String accountId;

    /** tenant_id */
    public String tenantId;

    /** owner_type */
    public String ownerType;

    /** owner_no */
    public String ownerNo;

    /** bank_name */
    public String bankName;

    /** account_name_cipher */
    public String accountNameCipher;

    /** account_no_cipher */
    public String accountNoCipher;

    /** account_no_mask */
    public String accountNoMask;

    /** status */
    public String status;

    /** effective_at */
    public java.time.LocalDateTime effectiveAt;

    /** change_ref */
    public String changeRef;

    /** account_no_hash */
    public String accountNoHash;

    /* ===== v14（F09）：申请 / 复核 / T+1 生效留痕 ===== */

    /** applicant */
    public String applicant;

    /** confirmation_id */
    public Long confirmationId;

    /** applied_at */
    public java.time.LocalDateTime appliedAt;

    /** reviewed_at */
    public java.time.LocalDateTime reviewedAt;

    /** verify_result */
    public String verifyResult;

    /** remark */
    public String remark;
}
