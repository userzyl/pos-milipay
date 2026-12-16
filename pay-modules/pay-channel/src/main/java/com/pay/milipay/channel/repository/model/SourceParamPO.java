package com.pay.milipay.channel.repository.model;

import java.lang.Integer;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * source_param 持久化对象（由已评审 DDL 生成）。
 * 字段与表列一一对应；金额为 long 分、费率为 int bp，禁止 double/BigDecimal 存金额。
 */
@TableName("source_param")
public class SourceParamPO {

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

    /** source_no */
    public String sourceNo;

    /** owner_tenant_id */
    public String ownerTenantId;

    /** sp_mch_no */
    public String spMchNo;

    /** key_cipher */
    public String keyCipher;

    /** key_tail */
    public String keyTail;

    /** cert_cipher */
    public String certCipher;

    /** cert_expire_at */
    public java.time.LocalDateTime certExpireAt;

    /** notify_url */
    public String notifyUrl;

    /** timeout_ms */
    public Integer timeoutMs;

    /** retry_times */
    public Integer retryTimes;

    /** close_seconds：关单时长（秒）；NULL = 渠道默认 */
    public Integer closeSeconds;

    /** param_version */
    public String paramVersion;
}
