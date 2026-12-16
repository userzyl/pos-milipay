package com.pay.milipay.route.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** route_weight 持久化对象（已评审 DDL 生成）。 */
@TableName("route_weight")
public class RouteWeightPO {
    @TableId(value="id", type=IdType.AUTO)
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

    /** source_no */
    public String sourceNo;

    /** weight */
    public Integer weight;

    /** version */
    public String version;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;

    /** status */
    public String status;
}
