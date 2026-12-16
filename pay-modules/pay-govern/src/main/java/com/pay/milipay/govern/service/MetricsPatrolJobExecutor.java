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
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-28 指标巡检（预警类，11 §1 / 25 §6.1）。
 *
 * <p>巡检观察窗口内任务失败与未恢复告警两项运行指标；任务失败按 jobCode 落 P2，
 * 未恢复告警只做汇总（避免与业务告警重复刷屏）。只读，不改任务状态与告警处置。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class MetricsPatrolJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(MetricsPatrolJobExecutor.class);
    static final String RULE = "JOB_FAILURE_METRIC";

    private final OpsQueryMapper opsMapper;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public MetricsPatrolJobExecutor(OpsQueryMapper opsMapper,
                                    ObjectProvider<AlertApi> alertApiProvider) {
        this.opsMapper = opsMapper;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-28";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<Map<String, Object>> failures;
        long openAlerts;
        try {
            failures = opsMapper.selectJobFailures(LocalDateTime.now().minusHours(1));
            openAlerts = opsMapper.countOpenAlerts();
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "metrics patrol query failed: " + e);
        }
        int alerted = 0;
        for (Map<String, Object> row : failures) {
            String jobCode = row.get("jobCode") == null ? null : String.valueOf(row.get("jobCode"));
            try {
                AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
                if (jobCode != null && alertApi != null && !alertApi.existsOpen(RULE, jobCode)) {
                    alertApi.raise(AlertApi.LEVEL_P2, RULE, jobCode);
                }
                alerted++;
            } catch (RuntimeException e) {
                log.warn("T-28 job failure alert failed jobCode={} err={}", jobCode, e.toString());
            }
        }
        return new Result(true, failures.size(), 0,
                "failedJobsLastHour=" + failures.size() + " alerted=" + alerted
                        + " openAlerts=" + openAlerts);
    }
}
