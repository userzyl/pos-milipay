package com.pay.milipay.risk.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.risk.mapper.RiskJobMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-34 风险巡检计划生成（准入预警，§5.3 / 25 §2.5）。
 *
 * <p>按 {@code risk_level} 与最近一次巡检的 {@code next_at}（HIGH 6 / MID 12 / LOW 24 个月）
 * 找出到期未巡检商户，落 P3 计划提醒。本任务<b>不生成巡检结论</b>——结论必须由
 * {@link RiskInspectionService#create} 按实际检查结果录入，定时器不得替人写 PASS。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskInspectionPlanJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(RiskInspectionPlanJobExecutor.class);
    static final String RULE = "RISK_INSPECTION_DUE";

    private final RiskJobMapper jobMapper;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public RiskInspectionPlanJobExecutor(RiskJobMapper jobMapper,
                                         ObjectProvider<AlertApi> alertApiProvider) {
        this.jobMapper = jobMapper;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-34";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<Map<String, Object>> due;
        try {
            due = jobMapper.selectInspectionDue(LocalDateTime.now(), 500);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "inspection due query failed: " + e);
        }
        if (due.isEmpty()) {
            return new Result(true, 0, 0, "no merchant inspection due");
        }
        int alerted = 0;
        for (Map<String, Object> row : due) {
            String tenantId = text(row.get("tenantId"));
            String mchNo = text(row.get("mchNo"));
            String ref = tenantId + ":" + mchNo;
            try {
                AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
                if (alertApi != null && !alertApi.existsOpen(RULE, ref)) {
                    alertApi.raise("P3", RULE, ref);
                }
                alerted++;
            } catch (RuntimeException e) {
                log.warn("T-34 inspection plan alert failed ref={} err={}", ref, e.toString());
            }
        }
        return new Result(true, due.size(), 0,
                "dueMerchants=" + due.size() + " planned=" + alerted
                        + " (no inspection result fabricated)");
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
