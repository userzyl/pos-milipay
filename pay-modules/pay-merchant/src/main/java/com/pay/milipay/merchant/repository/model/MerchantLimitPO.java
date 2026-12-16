package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** merchant_limit 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("merchant_limit")
public class MerchantLimitPO {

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

    /** mch_no */
    public String mchNo;

    /** tenant_id */
    public String tenantId;

    /** single_limit */
    public Long singleLimit;

    /** daily_limit */
    public Long dailyLimit;

    /** monthly_limit */
    public Long monthlyLimit;

    /** approval_no */
    public String approvalNo;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;
}
