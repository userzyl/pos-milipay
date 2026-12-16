package com.pay.milipay.channel.repository.model;

import java.lang.Integer;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * channel_status_map 持久化对象（由已评审 DDL 生成）。
 * 字段与表列一一对应；金额为 long 分、费率为 int bp，禁止 double/BigDecimal 存金额。
 */
@TableName("channel_status_map")
public class ChannelStatusMapPO {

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

    /** channel_code */
    public String channelCode;

    /** raw_code */
    public String rawCode;

    /** platform_status */
    public String platformStatus;

    /** retryable */
    public Integer retryable;

    /** mapped_version */
    public String mappedVersion;

    /** reason */
    public String reason;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;
}
