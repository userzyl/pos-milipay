package com.pay.milipay.route.controller.dto;

import com.pay.milipay.route.service.RouteAdminService;

/** 路由权重请求 DTO（12 §11：请求 schema 来自 controller DTO）。 */
public record RouteWeightRequest(Long id, String sourceNo, Integer weight, String version,
                                 java.time.LocalDateTime effectiveFrom, String status) {
    public RouteAdminService.WeightCommand toCommand() {
        return new RouteAdminService.WeightCommand(id, sourceNo, weight, version, effectiveFrom, status);
    }
}
