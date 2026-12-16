package com.pay.milipay.route.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** source_allocation 持久化对象（V63，§4.10.4）。金额为 long 分。 */
@TableName("source_allocation")
public class SourceAllocationPO {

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

    /** source_no */
    public String sourceNo;

    /** mch_no */
    public String mchNo;

    /** scene；NULL = 该号源全部场景 */
    public String scene;

    /** allocated_fen */
    public Long allocatedFen;

    /** used_fen */
    public Long usedFen;

    /** ACTIVE / REVOKED */
    public String status;

    /** granted_by */
    public String grantedBy;

    /** granted_at */
    public java.time.LocalDateTime grantedAt;

    /** revoked_at */
    public java.time.LocalDateTime revokedAt;

    /** revoke_reason */
    public String revokeReason;
}
