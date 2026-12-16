package com.pay.milipay.route.controller.dto;

import com.pay.milipay.route.service.RouteAdminService;

/** 路由降级请求 DTO（12 §11：请求 schema 来自 controller DTO）。 */
public record RouteDegradeRequest(Long id, String switchCode, String scopeType, String scopeValue,
                                  String level, String reason, String triggeredBy,
                                  Integer autoRecover) {
    public RouteAdminService.DegradeCommand toCommand() {
        return new RouteAdminService.DegradeCommand(id, switchCode, scopeType, scopeValue,
                level, reason, triggeredBy, autoRecover);
    }
}
