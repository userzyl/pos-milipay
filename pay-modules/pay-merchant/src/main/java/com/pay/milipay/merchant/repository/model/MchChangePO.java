package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** mch_change 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("mch_change")
public class MchChangePO {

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

    /** change_no */
    public String changeNo;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** change_type */
    public String changeType;

    /** material_doc_ref */
    public String materialDocRef;

    /** rate_version_no */
    public String rateVersionNo;

    /** status */
    public String status;

    /** operator */
    public String operator;
}
