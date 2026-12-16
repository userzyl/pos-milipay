package com.pay.milipay.channel.repository.model;

import java.lang.Integer;
import java.time.LocalDateTime;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * channel_capability 持久化对象（由已评审 DDL 生成）。
 * 字段与表列一一对应；金额为 long 分、费率为 int bp，禁止 double/BigDecimal 存金额。
 */
@TableName("channel_capability")
public class ChannelCapabilityPO {

    @TableId(value = "id", type = IdType.AUTO)
    public Long id;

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

    /** scene_code */
    public String sceneCode;

    /** supported */
    public Integer supported;

    /** limit_tier */
    public String limitTier;

    /** settle_mode */
    public String settleMode;

    /** version */
    public String version;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;
}
