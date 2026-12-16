package com.pay.milipay.risk.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** evidence_package 持久化对象（已评审 DDL 生成）。 */
@TableName("evidence_package")
public class EvidencePackagePO {
    @TableId(value="id", type=IdType.AUTO)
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

    /** package_no */
    public String packageNo;

    /** hold_no */
    public String holdNo;

    /** tenant_id */
    public String tenantId;

    /** scope */
    public String scope;

    /** row_cnt */
    public Integer rowCnt;

    /** file_ref */
    public String fileRef;

    /** file_hash */
    public String fileHash;

    /** generated_by */
    public String generatedBy;

    /** approved_by */
    public String approvedBy;

    /** purpose */
    public String purpose;

    /** generated_at */
    public java.time.LocalDateTime generatedAt;
}
