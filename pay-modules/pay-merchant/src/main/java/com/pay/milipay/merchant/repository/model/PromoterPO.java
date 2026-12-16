package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** promoter 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("promoter")
public class PromoterPO {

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

    /** promoter_no */
    public String promoterNo;

    /** tenant_id */
    public String tenantId;

    /** sp_no */
    public String spNo;

    /** name */
    public String name;

    /** invite_code */
    public String inviteCode;

    /** status */
    public String status;

    /** joined_at */
    public java.time.LocalDateTime joinedAt;
}
