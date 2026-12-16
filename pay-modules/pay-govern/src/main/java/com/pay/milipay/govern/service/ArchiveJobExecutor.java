package com.pay.milipay.govern.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.govern.mapper.OpsQueryMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-36 归档（维护类，19 §9.1 / 25 §5）。
 *
 * <p>对已注销且超过归档周期未归档的租户执行导出归档（{@link DataLifecycleActionService#archive}），
 * 事前过 Legal Hold 闸门（{@link DataLifecycleGuardService}）。<b>只导出不删除</b>；
 * 有保全登记则整租户跳过并计入 skipped，不执行任何删除动作。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ArchiveJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(ArchiveJobExecutor.class);

    private final OpsQueryMapper opsMapper;
    private final DataLifecycleGuardService guardService;
    private final DataLifecycleActionService actionService;

    @Value("${pay.lifecycle.archive-interval-days:30}")
    private long archiveIntervalDays = 30L;

    public ArchiveJobExecutor(OpsQueryMapper opsMapper,
                              DataLifecycleGuardService guardService,
                              DataLifecycleActionService actionService) {
        this.opsMapper = opsMapper;
        this.guardService = guardService;
        this.actionService = actionService;
    }

    @Override
    public String jobCode() {
        return "T-36";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDateTime before = LocalDateTime.now().minusDays(Math.max(1, archiveIntervalDays));
        List<Map<String, Object>> tenants;
        try {
            tenants = opsMapper.selectTenantsArchiveDue(before, 200);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "archive tenants query failed: " + e);
        }
        if (tenants.isEmpty()) {
            return new Result(true, 0, 0, "no closed tenant due for archive");
        }
        int archived = 0;
        int rows = 0;
        int skipped = 0;
        for (Map<String, Object> row : tenants) {
            String tenantId = row.get("tenantId") == null ? null : String.valueOf(row.get("tenantId"));
            if (tenantId == null) {
                continue;
            }
            try {
                guardService.assertArchiveAllowed(tenantId);
                rows += actionService.archive(tenantId);
                archived++;
            } catch (RuntimeException e) {
                skipped++;
                log.warn("T-36 archive skipped tenant={} reason={}", tenantId, e.getMessage());
            }
        }
        return new Result(true, archived, 0,
                "tenants=" + tenants.size() + " archived=" + archived
                        + " rows=" + rows + " skipped=" + skipped + " (no delete)");
    }
}
