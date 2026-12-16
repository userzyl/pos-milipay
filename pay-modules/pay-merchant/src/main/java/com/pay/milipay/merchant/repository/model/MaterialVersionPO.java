package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** material_version 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("material_version")
public class MaterialVersionPO {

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

    /** owner_type */
    public String ownerType;

    /** owner_no */
    public String ownerNo;

    /** doc_type */
    public String docType;

    /** file_ref */
    public String fileRef;

    /** file_hash */
    public String fileHash;

    /** status */
    public String status;

    /** reviewed_by */
    public String reviewedBy;

    /** reviewed_at */
    public java.time.LocalDateTime reviewedAt;

    /** reject_reason */
    public String rejectReason;
}
