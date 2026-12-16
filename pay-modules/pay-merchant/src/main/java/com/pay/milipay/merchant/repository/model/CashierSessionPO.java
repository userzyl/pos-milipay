package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** cashier_session 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("cashier_session")
public class CashierSessionPO {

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

    /** session_no */
    public String sessionNo;

    /** tenant_id */
    public String tenantId;

    /** pay_no */
    public String payNo;

    /** token_hash */
    public String tokenHash;

    /** amount */
    public Long amount;

    /** merchant_name */
    public String merchantName;

    /** subject */
    public String subject;

    /** pay_methods */
    public String payMethods;

    /** status */
    public String status;

    /** expire_at */
    public java.time.LocalDateTime expireAt;

    /** consumed_at */
    public java.time.LocalDateTime consumedAt;

    /** return_url */
    public String returnUrl;
}
