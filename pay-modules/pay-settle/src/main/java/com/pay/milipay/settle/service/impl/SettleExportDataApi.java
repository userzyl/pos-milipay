package com.pay.milipay.settle.service.impl;

import com.pay.milipay.contracts.govern.ExportDataApi;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.service.SettleQueryService;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 结算域导出数据端口。 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SettleExportDataApi implements ExportDataApi {

    private final SettleQueryService settleQueryService;

    public SettleExportDataApi(SettleQueryService settleQueryService) {
        this.settleQueryService = settleQueryService;
    }

    @Override
    public boolean supports(String kind) {
        return SETTLE.equals(kind);
    }

    @Override
    public List<Map<String, Object>> rows(String kind, Map<String, Object> filters, int limit) {
        return settleQueryService.settlements(text(filters, "tenantId"), text(filters, "status"),
                text(filters, "period"), Math.max(1, Math.min(limit, 10000)))
                .stream().map(SettleExportDataApi::row).toList();
    }

    private static Map<String, Object> row(SettleOrderPO po) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("settle_no", po.settleNo);
        row.put("tenant_id", po.tenantId);
        row.put("period", po.period);
        row.put("gross", po.gross);
        row.put("net", po.net);
        row.put("status", po.status);
        return row;
    }

    private static String text(Map<String, Object> filters, String key) {
        Object value = filters == null ? null : filters.get(key);
        return value == null ? null : value.toString();
    }
}
