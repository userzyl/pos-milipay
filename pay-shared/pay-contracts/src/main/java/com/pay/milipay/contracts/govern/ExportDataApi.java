package com.pay.milipay.contracts.govern;

import java.util.List;
import java.util.Map;

/**
 * 导出数据端口：各业务模块只暴露“生成导出行”的能力，导出任务编排归 pay-govern。
 * 不通过 HTTP 互调，不共享事务。
 */
public interface ExportDataApi {

    String TRADE = "TRADE";
    String SETTLE = "SETTLE";
    String TENANTS = "TENANTS";
    String BILLS = "BILLS";
    String RENEWALS = "RENEWALS";
    String CHANNELS = "CHANNELS";
    String SOURCES = "SOURCES";
    String SERVICE_PROVIDERS = "SERVICE_PROVIDERS";
    String MERCHANTS = "MERCHANTS";
    String DIRECT_MERCHANTS = "DIRECT_MERCHANTS";

    boolean supports(String kind);

    List<Map<String, Object>> rows(String kind, Map<String, Object> filters, int limit);
}
