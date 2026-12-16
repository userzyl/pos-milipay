package com.pay.milipay.govern.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.govern.mapper.OpsQueryMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-33 租户欠费巡检/降档（预警类，§14.2 / B-20）。
 *
 * <p>按 {@code tenant_lifecycle.arrears_since} 计算逾期天数并调用
 * {@link TenantLifecycleService#applyDegrade}：系统可自动升到 L3；<b>升 L4 必须人工确认</b>，
 * 本任务固定传 {@code manualConfirmed=false}，L4 被拒时落 P1 提醒人工复核，绝不自动停新交易。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class TenantArrearsPatrolJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(TenantArrearsPatrolJobExecutor.class);
    static final String RULE = "TENANT_DEGRADE_L4_MANUAL";

    private final OpsQueryMapper opsMapper;
    private final TenantLifecycleService lifecycleService;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public TenantArrearsPatrolJobExecutor(OpsQueryMapper opsMapper,
                                          TenantLifecycleService lifecycleService,
                                          ObjectProvider<AlertApi> alertApiProvider) {
        this.opsMapper = opsMapper;
        this.lifecycleService = lifecycleService;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-33";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<Map<String, Object>> arrears;
        try {
            arrears = opsMapper.selectArrearsTenants();
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "arrears tenants query failed: " + e);
        }
        if (arrears.isEmpty()) {
            return new Result(true, 0, 0, "no tenant in arrears");
        }
        LocalDate today = LocalDate.now();
        int degraded = 0;
        int manualBlocked = 0;
        int failed = 0;
        for (Map<String, Object> row : arrears) {
            String tenantId = row.get("tenantId") == null ? null : String.valueOf(row.get("tenantId"));
            Object since = row.get("arrearsSince");
            if (tenantId == null || !(since instanceof LocalDateTime sinceAt)) {
                continue;
            }
            long overdueDays = ChronoUnit.DAYS.between(sinceAt.toLocalDate(), today);
            if (overdueDays <= 0) {
                continue;
            }
            try {
                lifecycleService.applyDegrade(tenantId, overdueDays, false, "T-33");
                degraded++;
            } catch (RuntimeException e) {
                // L4 需要人工确认属预期分支；其它异常也按阻断处理并告警，不静默。
                if (e.getMessage() != null && e.getMessage().contains("人工确认")) {
                    manualBlocked++;
                    raiseL4(tenantId);
                } else {
                    failed++;
                    log.warn("T-33 degrade failed tenant={} overdueDays={} err={}",
                            tenantId, overdueDays, e.toString());
                }
            }
        }
        return new Result(failed == 0, degraded, failed,
                "arrears=" + arrears.size() + " degraded=" + degraded
                        + " l4ManualBlocked=" + manualBlocked + " failed=" + failed);
    }

    private void raiseL4(String tenantId) {
        try {
            AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
            if (alertApi != null && !alertApi.existsOpen(RULE, tenantId)) {
                alertApi.raise(AlertApi.LEVEL_P1, RULE, tenantId);
            }
        } catch (RuntimeException e) {
            log.warn("T-33 L4 manual alert failed tenant={} err={}", tenantId, e.toString());
        }
    }
}
