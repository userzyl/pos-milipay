package com.pay.milipay.merchant.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** dm_channel_config 持久化对象：直连商户渠道接入配置（一商户 × 一渠道一条）。 */
@TableName("dm_channel_config")
public class DmChannelConfigPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    /** version */
    public Integer version;

    /** tenant_id */
    public String tenantId;

    /** mch_no */
    public String mchNo;

    /** channel_code */
    public String channelCode;

    /** config_version：V3/V2/RSA2/CERT 等 */
    public String configVersion;

    /** config_json：渠道专属配置 JSON（密钥字段明文只存于此，接口只回掩码） */
    public String configJson;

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
}
