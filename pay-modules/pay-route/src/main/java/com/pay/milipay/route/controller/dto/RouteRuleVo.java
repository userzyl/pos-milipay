package com.pay.milipay.route.controller.dto;
import java.math.*;
import java.time.*;

import com.pay.milipay.route.repository.model.RouteRulePO;

import com.pay.milipay.common.api.PageResult;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;


/** RouteRulePO 的响应 VO；字段与 DO 一一对应，schema 名冻结为 RouteRulePO。 */
@Schema(name = "RouteRulePO")
public class RouteRuleVo {

    public Long id;
    public java.time.LocalDateTime createdAt;
    public java.time.LocalDateTime updatedAt;
    public String createdBy;
    public String updatedBy;
    public String traceId;
    public String ruleNo;
    public String ruleName;
    public Integer priority;
    public String sceneCode;
    public String categoryCode;
    public Long amountMin;
    public Long amountMax;
    public String regionCode;
    public String targetJson;
    public String version;
    public java.time.LocalDateTime effectiveFrom;
    public String status;

    public static RouteRuleVo of(RouteRulePO src) {
        if (src == null) {
            return null;
        }
        RouteRuleVo v = new RouteRuleVo();
        v.id = src.id;
        v.createdAt = src.createdAt;
        v.updatedAt = src.updatedAt;
        v.createdBy = src.createdBy;
        v.updatedBy = src.updatedBy;
        v.traceId = src.traceId;
        v.ruleNo = src.ruleNo;
        v.ruleName = src.ruleName;
        v.priority = src.priority;
        v.sceneCode = src.sceneCode;
        v.categoryCode = src.categoryCode;
        v.amountMin = src.amountMin;
        v.amountMax = src.amountMax;
        v.regionCode = src.regionCode;
        v.targetJson = src.targetJson;
        v.version = src.version;
        v.effectiveFrom = src.effectiveFrom;
        v.status = src.status;
        return v;
    }

    public static List<RouteRuleVo> ofList(List<RouteRulePO> src) {
        return src == null ? List.of() : src.stream().map(RouteRuleVo::of).toList();
    }

    public static PageResult<RouteRuleVo> ofPage(PageResult<RouteRulePO> src) {
        return PageResult.of(ofList(src.list()), src.total(), src.hasMore());
    }
}
