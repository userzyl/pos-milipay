package com.pay.milipay.govern.service.impl;

import com.pay.milipay.contracts.govern.ExportDataApi;
import com.pay.milipay.govern.service.GovernQueryService;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 治理域导出数据端口（租户/账单/续费）。 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class GovernExportDataApi implements ExportDataApi {

    private final GovernQueryService governQueryService;

    public GovernExportDataApi(GovernQueryService governQueryService) {
        this.governQueryService = governQueryService;
    }

    @Override
    public boolean supports(String kind) {
        return TENANTS.equals(kind) || BILLS.equals(kind) || RENEWALS.equals(kind);
    }

    @Override
    public List<Map<String, Object>> rows(String kind, Map<String, Object> filters, int limit) {
        return switch (kind) {
            case TENANTS -> governQueryService.exportTenants(text(filters, "status"));
            case BILLS -> governQueryService.exportBills(text(filters, "tenantId"), text(filters, "period"));
            case RENEWALS -> governQueryService.exportRenewals();
            default -> List.of();
        };
    }

    private static String text(Map<String, Object> filters, String key) {
        Object value = filters == null ? null : filters.get(key);
        return value == null ? null : value.toString();
    }
}
