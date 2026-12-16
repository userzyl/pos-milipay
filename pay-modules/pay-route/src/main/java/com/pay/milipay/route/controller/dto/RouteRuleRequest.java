package com.pay.milipay.route.controller.dto;

import com.pay.milipay.route.service.RouteAdminService;

/** 路由规则请求 DTO（12 §11：请求 schema 来自 controller DTO）。 */
public record RouteRuleRequest(Long id, String ruleNo, String ruleName, Integer priority,
                               String sceneCode, String categoryCode, Long amountMin, Long amountMax,
                               String regionCode, String targetJson, String version,
                               java.time.LocalDateTime effectiveFrom, String status) {
    public RouteAdminService.RuleCommand toCommand() {
        return new RouteAdminService.RuleCommand(id, ruleNo, ruleName, priority, sceneCode,
                categoryCode, amountMin, amountMax, regionCode, targetJson, version,
                effectiveFrom, status);
    }
}
