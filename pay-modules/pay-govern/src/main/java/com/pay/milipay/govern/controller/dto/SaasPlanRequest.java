package com.pay.milipay.govern.controller.dto;

import com.pay.milipay.govern.service.GovernQueryService;

/** 套餐配置请求 DTO（12 §11：请求 schema 来自 controller DTO）。 */
public record SaasPlanRequest(Long id, String planNo, String planName, String tier,
                              Integer quotaTxn, Integer quotaMch, Integer quotaSource,
                              String featureJson, String slaLevel, String supportLevel,
                              Long price, String status, String menuCodes) {
    public GovernQueryService.PlanCommand toCommand() {
        return new GovernQueryService.PlanCommand(id, planNo, planName, tier, quotaTxn, quotaMch,
                quotaSource, featureJson, slaLevel, supportLevel, price, status, menuCodes);
    }
}
