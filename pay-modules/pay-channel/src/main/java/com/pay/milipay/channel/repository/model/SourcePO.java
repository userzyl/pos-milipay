package com.pay.milipay.channel.repository.model;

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

    /** sp_no：归属服务商号；为空时按 owner_tenant_id 兜底 */
    public String spNo;

    /** channel_code */
    public String channelCode;

    /** region_tag：区域标签（服务商 + 渠道 + 区域唯一） */
    public String regionTag;

    /** credential_ref：凭证引用（凭证作用域是号源） */
    public String credentialRef;

    /** source_name */
    public String sourceName;

    /** upstream_type */
    public String upstreamType;

    /** status */
    public String status;

    /** route_disabled：批量摘路由标记；1 = 不进入路由候选集 */
    public Integer routeDisabled;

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
