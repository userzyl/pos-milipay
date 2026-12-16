package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** terminal 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("terminal")
public class TerminalPO {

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

    /** terminal_no */
    public String terminalNo;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** store_no */
    public String storeNo;

    /** device_type */
    public String deviceType;

    /** sn_cipher */
    public String snCipher;

    /** bind_status */
    public String bindStatus;

    /** status */
    public String status;

    /** bound_at */
    public java.time.LocalDateTime boundAt;

    /** last_online_at */
    public java.time.LocalDateTime lastOnlineAt;
}
