package com.pay.milipay.channel.entity;

import java.lang.Long;
import java.lang.Integer;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * source 持久化对象（由已评审 DDL 生成）。
 * 字段与表列一一对应；金额为 long 分、费率为 int bp，禁止 double/BigDecimal 存金额。
 */
@TableName("source")
public class SourcePO {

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

    /** channel_code */
    public String channelCode;

    /** source_name */
    public String sourceName;

    /** upstream_type */
    public String upstreamType;

    /** status */
    public String status;

    /** online_at */
    public java.time.LocalDateTime onlineAt;

    /** remain_quota */
    public Long remainQuota;

    /** success_rate */
    public java.math.BigDecimal successRate;

    /** unknown_cnt */
    public Integer unknownCnt;

    /** health_score */
    public Integer healthScore;
}
