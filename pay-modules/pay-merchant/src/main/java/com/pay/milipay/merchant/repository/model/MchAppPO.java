package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** mch_app 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("mch_app")
public class MchAppPO {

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

    /** app_id */
    public String appId;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** app_name */
    public String appName;

    /** notify_url */
    public String notifyUrl;

    /** ip_whitelist */
    public String ipWhitelist;

    /** scene_codes */
    public String sceneCodes;

    /** status */
    public String status;

    /** sign_type */
    public String signType;

    /** quota_ref */
    public String quotaRef;
}
