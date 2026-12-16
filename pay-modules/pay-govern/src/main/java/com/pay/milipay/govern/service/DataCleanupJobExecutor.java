package com.pay.milipay.govern.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.govern.mapper.OpsQueryMapper;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-38 数据清理（维护类，19 §9.1 / 25 §5）。
 *
 * <p>清理超过保留期的已投递/死信通知（{@link DataLifecycleActionService#cleanup}）。
 * 每个租户清理前必须过 Legal Hold 闸门（{@link DataLifecycleGuardService#assertCleanupAllowed}），
 * 命中保全即整租户跳过；本任务不清理交易/资金/对账主表。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class DataCleanupJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(DataCleanupJobExecutor.class);

    private final OpsQueryMapper opsMapper;
    private final DataLifecycleGuardService guardService;
    private final DataLifecycleActionService actionService;

    public DataCleanupJobExecutor(OpsQueryMapper opsMapper,
                                  DataLifecycleGuardService guardService,
                                  DataLifecycleActionService actionService) {
        this.opsMapper = opsMapper;
        this.guardService = guardService;
        this.actionService = actionService;
    }

    @Override
    public String jobCode() {
        return "T-38";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<String> tenants;
        try {
            tenants = opsMapper.selectLifecycleTenants(500);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "cleanup tenant query failed: " + e);
        }
        if (tenants.isEmpty()) {
            return new Result(true, 0, 0, "no tenant lifecycle record to clean");
        }
        int cleaned = 0;
        int skipped = 0;
        for (String tenantId : tenants) {
            try {
                guardService.assertCleanupAllowed(tenantId);
                cleaned += actionService.cleanup(tenantId);
            } catch (RuntimeException e) {
                // Legal Hold / 保全命中属正常阻断；其它异常也记录，不伪造清理成功。
                skipped++;
                log.warn("T-38 cleanup skipped tenant={} reason={}", tenantId, e.getMessage());
            }
        }
        return new Result(true, cleaned, 0,
                "tenants=" + tenants.size() + " cleanedRows=" + cleaned + " skipped=" + skipped);
    }
}
