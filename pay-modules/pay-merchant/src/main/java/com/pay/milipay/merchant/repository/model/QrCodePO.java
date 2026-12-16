package com.pay.milipay.merchant.repository.model;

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

    // ---- §6.8 收款码补列（租户库 v20） ----
    /** FIXED_OPEN 顾客输入 / INPUT_AMOUNT 收银员输入。 */
    public String amountMode;

    /** 终端码绑定的终端编号。 */
    public String terminalNo;

    /** 近 30 天扫码次数（展示用）。 */
    public Integer scanCount30d;
}
