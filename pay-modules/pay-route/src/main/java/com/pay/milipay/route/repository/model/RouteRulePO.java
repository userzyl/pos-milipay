package com.pay.milipay.route.repository.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/** route_rule 持久化对象（已评审 DDL 生成）。 */
@TableName("route_rule")
public class RouteRulePO {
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

    /** rule_no */
    public String ruleNo;

    /** rule_name */
    public String ruleName;

    /** priority */
    public Integer priority;

    /** scene_code */
    public String sceneCode;

    /** category_code */
    public String categoryCode;

    /** amount_min */
    public Long amountMin;

    /** amount_max */
    public Long amountMax;

    /** region_code */
    public String regionCode;

    /** target_json */
    public String targetJson;

    /** version */
    public String version;

    /** effective_from */
    public java.time.LocalDateTime effectiveFrom;

    /** status */
    public String status;
}
