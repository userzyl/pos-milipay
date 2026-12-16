package com.pay.milipay.govern.service;

import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.govern.repository.model.TenantLifecyclePO;
import com.pay.milipay.govern.repository.TenantLifecycleRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 数据生命周期任务入口（P0-1 / P1-13 / 19 §9.1）：对已到销毁期的租户执行归档/清理/销毁。
 *
 * <p>执行前按实际商户/账户作用域校验 MCH/ACCOUNT/TENANT 保全；任一命中整体跳过。
 * 销毁必须先有已通过的 DESTROY 审批单，按导出→删除→销毁→出证明执行；无审批不执行任何动作。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class DataLifecycleJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(DataLifecycleJobExecutor.class);

    private final TenantLifecycleRepository lifecycleMapper;
    private final DataLifecycleGuardService guardService;
    private final DataLifecycleActionService actionService;

    public DataLifecycleJobExecutor(TenantLifecycleRepository lifecycleMapper,
                                    DataLifecycleGuardService guardService,
                                    DataLifecycleActionService actionService) {
        this.lifecycleMapper = lifecycleMapper;
        this.guardService = guardService;
        this.actionService = actionService;
    }

    @Override
    public String jobCode() {
        return "T-LIFECYCLE";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<TenantLifecyclePO> due = lifecycleMapper.selectList(new Query<TenantLifecyclePO>()
                .isNotNull("purge_due_at").le("purge_due_at", LocalDateTime.now()));
        int ok = 0;
        int blocked = 0;
        long archived = 0;
        long cleaned = 0;
        long destroyed = 0;
        for (TenantLifecyclePO po : due) {
            try {
                // 按实际商户/账户作用域匹配，任一 MCH/ACCOUNT/TENANT 保全都阻断。
                guardService.assertArchiveAllowed(po.tenantId);
                guardService.assertCleanupAllowed(po.tenantId);
                guardService.assertDestroyAllowed(po.tenantId);
                // 销毁前置审批：没有已通过的 DESTROY 单则整个租户不动。
                actionService.assertDestroyApproved(po.tenantId);

                archived += actionService.archive(po.tenantId);
                cleaned += actionService.cleanup(po.tenantId);
                destroyed += actionService.destroy(po.tenantId);
                ok++;
            } catch (RuntimeException e) {
                blocked++;
                log.warn("data lifecycle blocked tenant={} reason={}", po.tenantId, e.getMessage());
            }
        }
        return new Result(true, due.size(), blocked,
                "allowed=" + ok + " blocked=" + blocked + " archived=" + archived
                        + " cleaned=" + cleaned + " destroyed=" + destroyed);
    }
}
