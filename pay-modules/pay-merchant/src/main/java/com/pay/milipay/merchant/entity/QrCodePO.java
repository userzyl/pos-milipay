package com.pay.milipay.merchant.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** qr_code 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("qr_code")
public class QrCodePO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    /** version */
    public Integer version;

    /** created_at */
    public java.time.LocalDateTime createdAt;

    /** updated_at */
    public java.time.LocalDateTime updatedAt;

    /** updated_by */
    public String updatedBy;

    /** trace_id */
    public String traceId;

    /** qr_no */
    public String qrNo;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** store_no */
    public String storeNo;

    /** qr_type */
    public String qrType;

    /** payload_ref */
    public String payloadRef;

    /** status */
    public String status;

    /** created_by */
    public String createdBy;

    /** disabled_at */
    public java.time.LocalDateTime disabledAt;
}
