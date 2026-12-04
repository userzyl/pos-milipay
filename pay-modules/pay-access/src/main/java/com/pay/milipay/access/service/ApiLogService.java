package com.pay.milipay.access.service;

import com.pay.milipay.access.entity.ApiLogPO;
import com.pay.milipay.access.mapper.ApiLogMapper;
import com.pay.milipay.common.trace.TraceContext;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 开放接口调用日志（26 T-97）。只记元数据，不落请求/响应正文；
 * 写失败只告警，不影响商户响应（业务响应优先）。
 */
@Service
@ConditionalOnProperty(prefix = "pay.access", name = "enabled", havingValue = "true")
public class ApiLogService {

    private static final Logger log = LoggerFactory.getLogger(ApiLogService.class);

    private final ApiLogMapper apiLogMapper;

    public ApiLogService(ApiLogMapper apiLogMapper) {
        this.apiLogMapper = apiLogMapper;
    }

    public void record(String appId, String tenantId, String path, String method, int httpCode,
                       String bizCode, Integer costMs, String clientIp) {
        try {
            ApiLogPO po = new ApiLogPO();
            po.logNo = System.currentTimeMillis();
            po.appId = appId == null ? "" : appId;
            po.tenantId = tenantId == null ? "" : tenantId;
            po.path = truncate(path, 128);
            po.method = truncate(method, 8);
            po.httpCode = httpCode;
            po.bizCode = bizCode;
            po.costMs = costMs;
            po.clientIp = truncate(clientIp, 64);
            po.traceId = TraceContext.traceId() == null ? "" : TraceContext.traceId();
            po.requestedAt = LocalDateTime.now();
            po.createdBy = "access";
            apiLogMapper.insert(po);
        } catch (RuntimeException e) {
            log.warn("api_log persist failed appId={} path={}", appId, path);
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
