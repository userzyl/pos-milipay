package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** store 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("store")
public class StorePO {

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

    /** store_no */
    public String storeNo;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** store_name */
    public String storeName;

    /** address */
    public String address;

    /** business_hours */
    public String businessHours;

    /** app_id */
    public String appId;

    /** status */
    public String status;
}
