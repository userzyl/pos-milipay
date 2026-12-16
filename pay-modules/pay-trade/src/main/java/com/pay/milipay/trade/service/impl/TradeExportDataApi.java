package com.pay.milipay.trade.service.impl;

import com.pay.milipay.contracts.govern.ExportDataApi;
import com.pay.milipay.trade.service.TradeOrderService;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 交易域导出数据端口。 */
@Component
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class TradeExportDataApi implements ExportDataApi {

    private final TradeOrderService tradeOrderService;

    public TradeExportDataApi(TradeOrderService tradeOrderService) {
        this.tradeOrderService = tradeOrderService;
    }

    @Override
    public boolean supports(String kind) {
        return TRADE.equals(kind);
    }

    @Override
    public List<Map<String, Object>> rows(String kind, Map<String, Object> filters, int limit) {
        return tradeOrderService.exportRows(text(filters, "tenantId"), text(filters, "status"),
                text(filters, "mchNo"), text(filters, "payNo"));
    }

    private static String text(Map<String, Object> filters, String key) {
        Object value = filters == null ? null : filters.get(key);
        return value == null ? null : value.toString();
    }
}
