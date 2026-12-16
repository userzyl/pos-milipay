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
 * T-30 告警升级（预警类，25 §6 升级路径）。
 *
 * <p>P0 超过 30 分钟未确认、P1 超过 15 分钟未确认时，升一条 P0 升级告警
 * （规则 {@code ALERT_ESCALATION}，对象=原告警号），由值班链路触达技术/业务负责人。
 * 只新增升级告警，不修改原告警的等级与处置记录。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class AlertEscalationJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(AlertEscalationJobExecutor.class);
    static final String RULE = "ALERT_ESCALATION";

    private final OpsQueryMapper opsMapper;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public AlertEscalationJobExecutor(OpsQueryMapper opsMapper,
                                      ObjectProvider<AlertApi> alertApiProvider) {
        this.opsMapper = opsMapper;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-30";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDateTime now = LocalDateTime.now();
        List<Map<String, Object>> p0;
        List<Map<String, Object>> p1;
        try {
            p0 = opsMapper.selectUnackedAlerts("P0", now.minusMinutes(30), 200);
            p1 = opsMapper.selectUnackedAlerts("P1", now.minusMinutes(15), 200);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "alert escalation query failed: " + e);
        }
        int escalated = 0;
        for (Map<String, Object> row : concat(p0, p1)) {
            String alertNo = row.get("alertNo") == null ? null : String.valueOf(row.get("alertNo"));
            if (alertNo == null) {
                continue;
            }
            try {
                AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
                if (alertApi != null && !alertApi.existsOpen(RULE, alertNo)) {
                    alertApi.raise("P0", RULE, alertNo);
                }
                escalated++;
            } catch (RuntimeException e) {
                log.warn("T-30 escalation failed alertNo={} err={}", alertNo, e.toString());
            }
        }
        if (p0.isEmpty() && p1.isEmpty()) {
            return new Result(true, 0, 0, "no unacked P0/P1 over SLA");
        }
        return new Result(true, escalated, 0,
                "p0Over30m=" + p0.size() + " p1Over15m=" + p1.size() + " escalated=" + escalated);
    }

    private static List<Map<String, Object>> concat(List<Map<String, Object>> a,
                                                    List<Map<String, Object>> b) {
        java.util.List<Map<String, Object>> all = new java.util.ArrayList<>(a);
        all.addAll(b);
        return all;
    }
}
