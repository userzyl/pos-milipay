package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** app_secret 持久化对象（由已评审 DDL 生成）；金额 long 分、费率 int bp。 */
@TableName("app_secret")
public class AppSecretPO {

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

    /** secret_id */
    public String secretId;

    /** app_id */
    public String appId;

    /** tenant_id */
    public String tenantId;

    /** secret_cipher */
    public String secretCipher;

    /** secret_tail */
    public String secretTail;

    /** status */
    public String status;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;

    /** expire_at */
    public java.time.LocalDateTime expireAt;

    /** rotated_from */
    public String rotatedFrom;
}
