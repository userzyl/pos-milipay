package com.pay.milipay.settle.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.settle.mapper.SettleDerivationMapper;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-09 尾差台账汇总（资金类，§10.5 / 25 §2.1）。
 *
 * <p>汇总 5901 尾差过渡科目的挂账余额（{@link SettleDerivationMapper#selectTailDiffTenants}）。
 * 日终重分配由 T-08 执行；本任务只汇总与告警，避免两个任务重复冲销同一笔挂账。
 * 非零即落 P2 提醒并写清租户与余额。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class TailDiffSummaryJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(TailDiffSummaryJobExecutor.class);
    static final String RULE = "TAIL_DIFF_OUTSTANDING";
    private static final DateTimeFormatter BASIC = DateTimeFormatter.BASIC_ISO_DATE;

    private final SettleDerivationMapper derivationMapper;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public TailDiffSummaryJobExecutor(SettleDerivationMapper derivationMapper,
                                      ObjectProvider<AlertApi> alertApiProvider) {
        this.derivationMapper = derivationMapper;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-09";
    }

    @Override
    public Result execute(Integer shardNo) {
        String period = LocalDate.now().minusDays(1).format(BASIC);
        List<Map<String, Object>> tenants;
        try {
            tenants = derivationMapper.selectTailDiffTenants();
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "tail diff summary query failed: " + e);
        }
        if (tenants.isEmpty()) {
            return new Result(true, 0, 0, "period=" + period + " no outstanding tail diff (5901=0)");
        }
        int alerted = 0;
        for (Map<String, Object> row : tenants) {
            String tenantId = text(row.get("tenantId"));
            Object balance = row.get("parkedBalance");
            log.warn("T-09 tail diff outstanding tenant={} parkedBalance={}", tenantId, balance);
            try {
                AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
                String ref = period + ":" + tenantId;
                if (alertApi != null && !alertApi.existsOpen(RULE, ref)) {
                    alertApi.raise(AlertApi.LEVEL_P2, RULE, ref);
                }
                alerted++;
            } catch (RuntimeException e) {
                log.warn("T-09 tail diff alert failed tenant={} err={}", tenantId, e.toString());
            }
        }
        return new Result(true, tenants.size(), 0,
                "period=" + period + " outstandingTenants=" + tenants.size() + " alerted=" + alerted
                        + " (carry-forward is T-08)");
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
