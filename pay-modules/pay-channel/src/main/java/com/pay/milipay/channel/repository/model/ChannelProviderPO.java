package com.pay.milipay.channel.repository.model;

import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * channel_provider 持久化对象（V109 / S12：L0 通道商主档，由已评审迁移生成）。
 * 字段与表列一一对应；本表为平台域只读主数据（B 类 SHARED_READONLY）。
 */
@TableName("channel_provider")
public class ChannelProviderPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

    /** version */
    public Integer version;

    /** created_at */
    public LocalDateTime createdAt;

    /** updated_at */
    public LocalDateTime updatedAt;

    /** created_by */
    public String createdBy;

    /** updated_by */
    public String updatedBy;

    /** trace_id */
    public String traceId;

    /** provider_no */
    public String providerNo;

    /** provider_name */
    public String providerName;

    /** status */
    public String status;

    /** api_baseline */
    public String apiBaseline;

    /** remark */
    public String remark;
}
