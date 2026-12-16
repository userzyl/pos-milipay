package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** sp_deposit 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("sp_deposit")
public class SpDepositPO {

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

    /** deposit_no */
    public String depositNo;

    /** sp_no */
    public String spNo;

    /** tenant_id */
    public String tenantId;

    /** amount */
    public Long amount;

    /** frozen_amount */
    public Long frozenAmount;

    /** deducted_amount */
    public Long deductedAmount;

    /** refunded_amount */
    public Long refundedAmount;

    /** balance */
    public Long balance;

    /** status */
    public String status;
}
