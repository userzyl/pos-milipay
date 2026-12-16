package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** promoter_relation 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("promoter_relation")
public class PromoterRelationPO {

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

    /** relation_no */
    public String relationNo;

    /** tenant_id */
    public String tenantId;

    /** promoter_no */
    public String promoterNo;

    /** mch_no */
    public String mchNo;

    /** bound_at */
    public java.time.LocalDateTime boundAt;

    /** status */
    public String status;
}
