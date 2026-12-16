package com.pay.milipay.govern.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.govern.mapper.OpsQueryMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-37 补归档（维护类，25 §5）。
 *
 * <p>对临近销毁期且归档缺口超过周期的租户新建一次归档记录（<b>只补不删</b>，
 * 不回迁覆盖历史归档）；补归档后与上次归档行数比对，出现减少即视为数据缺失，
 * 落 P1 告警并计入失败，绝不把差额写成成功。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ReArchiveJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(ReArchiveJobExecutor.class);
    static final String RULE = "ARCHIVE_ROW_SHRINK";

    private final OpsQueryMapper opsMapper;
    private final DataLifecycleGuardService guardService;
    private final DataLifecycleActionService actionService;
    private final ObjectProvider<AlertApi> alertApiProvider;

    @Value("${pay.lifecycle.archive-interval-days:30}")
    private long archiveIntervalDays = 30L;

    @Value("${pay.lifecycle.rearchive-lead-days:7}")
    private long leadDays = 7L;

    public ReArchiveJobExecutor(OpsQueryMapper opsMapper,
                                DataLifecycleGuardService guardService,
                                DataLifecycleActionService actionService,
                                ObjectProvider<AlertApi> alertApiProvider) {
        this.opsMapper = opsMapper;
        this.guardService = guardService;
        this.actionService = actionService;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-37";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDateTime before = LocalDateTime.now().minusDays(Math.max(1, archiveIntervalDays));
        LocalDateTime deadline = LocalDateTime.now().plusDays(Math.max(0, leadDays));
        List<Map<String, Object>> tenants;
        try {
            tenants = opsMapper.selectArchiveGapTenants(before, deadline, 200);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "archive gap query failed: " + e);
        }
        if (tenants.isEmpty()) {
            return new Result(true, 0, 0, "no archive gap tenant");
        }
        int done = 0;
        int failed = 0;
        int skipped = 0;
        for (Map<String, Object> row : tenants) {
            String tenantId = row.get("tenantId") == null ? null : String.valueOf(row.get("tenantId"));
            if (tenantId == null) {
                continue;
            }
            long previous = num(row.get("lastRowCnt"));
            try {
                guardService.assertArchiveAllowed(tenantId);
                int rows = actionService.archive(tenantId);
                if (rows < previous) {
                    // 归档行数减少 = 源数据缺失或上次归档误删，必须人工核查，不能当成功。
                    failed++;
                    raise(tenantId);
                    log.warn("T-37 archive shrink tenant={} previous={} now={}", tenantId, previous, rows);
                } else {
                    done++;
                }
            } catch (RuntimeException e) {
                skipped++;
                log.warn("T-37 re-archive skipped tenant={} reason={}", tenantId, e.getMessage());
            }
        }
        return new Result(failed == 0, done, failed,
                "tenants=" + tenants.size() + " reArchived=" + done
                        + " failed=" + failed + " skipped=" + skipped + " (append only)");
    }

    private void raise(String tenantId) {
        try {
            AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
            if (alertApi != null && !alertApi.existsOpen(RULE, tenantId)) {
                alertApi.raise(AlertApi.LEVEL_P1, RULE, tenantId);
            }
        } catch (RuntimeException e) {
            log.warn("T-37 archive shrink alert failed tenant={} err={}", tenantId, e.toString());
        }
    }

    private static long num(Object value) {
        return value instanceof Number n ? n.longValue() : 0L;
    }
}
