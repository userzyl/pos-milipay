package com.pay.milipay.govern.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.govern.domain.constant.JobRegistry;
import com.pay.milipay.govern.mapper.OpsQueryMapper;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-29 阈值判定（预警类，25 §6.1#13）。
 *
 * <p>资金类任务连续 2 次失败立即 P0（不是等第三次）。只判定与告警，不改任务记录。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class JobThresholdJudgeJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(JobThresholdJudgeJobExecutor.class);
    static final String RULE = "JOB_FAILED_CONSECUTIVE";

    private final OpsQueryMapper opsMapper;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public JobThresholdJudgeJobExecutor(OpsQueryMapper opsMapper,
                                        ObjectProvider<AlertApi> alertApiProvider) {
        this.opsMapper = opsMapper;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-29";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<String> financialCodes = JobRegistry.all().stream()
                .filter(definition -> definition.financial())
                .map(JobRegistry.Definition::code)
                .toList();
        int breaches = 0;
        int checked = 0;
        for (String jobCode : financialCodes) {
            try {
                List<String> statuses = opsMapper.selectRecentJobStatuses(jobCode, 2);
                checked++;
                if (statuses.size() == 2
                        && "FAILED".equals(statuses.get(0))
                        && "FAILED".equals(statuses.get(1))) {
                    breaches++;
                    raise(jobCode);
                }
            } catch (RuntimeException e) {
                log.warn("T-29 threshold check failed jobCode={} err={}", jobCode, e.toString());
            }
        }
        return new Result(true, breaches, 0,
                "financialJobsChecked=" + checked + " consecutiveFailureBreaches=" + breaches);
    }

    private void raise(String jobCode) {
        try {
            AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
            if (alertApi != null && !alertApi.existsOpen(RULE, jobCode)) {
                alertApi.raise("P0", RULE, jobCode);
            }
        } catch (RuntimeException e) {
            log.warn("T-29 alert failed jobCode={} err={}", jobCode, e.toString());
        }
    }
}
