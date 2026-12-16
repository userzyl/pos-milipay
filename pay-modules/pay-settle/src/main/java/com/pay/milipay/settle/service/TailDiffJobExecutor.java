package com.pay.milipay.settle.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-08 尾差归集执行器（V105 / §10.5 日终重分配）：扫描 5901 余额非零的租户，
 * 逐租户执行 {@link TailDiffService#carryForward}（冲销上一日挂账、重分配到应付商户结算款）。
 *
 * <p>幂等：冲销凭证 ref_no=TAIL-REV:{tenant}:{period}（按业务日期）；余额为零的租户不产生凭证。
 * 该任务在 V53 已登记（financial=1，资金属性，执行需走复核编排），V67 曾因无执行器置 DISABLED，
 * 现执行器就位后可由运维按 V53 编辑边界恢复 ENABLED（本迁移不改其状态）。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class TailDiffJobExecutor implements com.pay.milipay.contracts.govern.JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(TailDiffJobExecutor.class);

    private final com.pay.milipay.settle.mapper.SettleDerivationMapper derivationMapper;
    private final TailDiffService tailDiffService;

    public TailDiffJobExecutor(com.pay.milipay.settle.mapper.SettleDerivationMapper derivationMapper,
                               TailDiffService tailDiffService) {
        this.derivationMapper = derivationMapper;
        this.tailDiffService = tailDiffService;
    }

    @Override
    public String jobCode() {
        return "T-08";
    }

    @Override
    public Result execute(Integer shardNo) {
        String period = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        List<Map<String, Object>> tenants;
        try {
            tenants = derivationMapper.selectTailDiffTenants();
        } catch (RuntimeException e) {
            return new Result(false, 0, 1, "tail tenants query failed: " + e);
        }
        int done = 0;
        int failed = 0;
        for (Map<String, Object> row : tenants) {
            String tenantId = String.valueOf(row.get("tenantId"));
            try {
                tailDiffService.carryForward(tenantId, period);
                done++;
            } catch (RuntimeException e) {
                failed++;
                log.warn("tail diff carry forward failed tenant={} err={}", tenantId, e.toString());
            }
        }
        return new Result(failed == 0, done, failed, "period=" + period + " carried=" + done + " failed=" + failed);
    }
}
