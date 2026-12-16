package com.pay.milipay.settle.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.settle.mapper.SettleJobMapper;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-10 保证金流水核对（资金类，FIN-09 / 25 §2.1）。
 *
 * <p>按租户+服务商校验保证金余额恒等式：
 * {@code 最新 balance_after = ΣPAY − ΣFREEZE − ΣREFUND}（DEDUCT 只动冻结/已抵扣，不动可用）。
 * 不一致落 P1 告警，只读核对，不自动补记或冲正。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class GuaranteeFlowCheckJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(GuaranteeFlowCheckJobExecutor.class);
    static final String RULE = "GUARANTEE_FLOW_MISMATCH";

    private final SettleJobMapper jobMapper;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public GuaranteeFlowCheckJobExecutor(SettleJobMapper jobMapper,
                                         ObjectProvider<AlertApi> alertApiProvider) {
        this.jobMapper = jobMapper;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-10";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<Map<String, Object>> mismatched;
        try {
            mismatched = jobMapper.selectGuaranteeFlowMismatch(500);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "guarantee flow query failed: " + e);
        }
        if (mismatched.isEmpty()) {
            return new Result(true, 0, 0, "all guarantee flows match latest balance_after");
        }
        int alerted = 0;
        for (Map<String, Object> row : mismatched) {
            String tenantId = text(row.get("tenantId"));
            String spNo = text(row.get("spNo"));
            String ref = tenantId + ":" + spNo;
            log.warn("T-10 guarantee mismatch tenant={} spNo={} derived={} last={}",
                    tenantId, spNo, row.get("derivedBalance"), row.get("lastBalance"));
            try {
                AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
                if (alertApi != null && !alertApi.existsOpen(RULE, ref)) {
                    alertApi.raise(AlertApi.LEVEL_P1, RULE, ref);
                }
                alerted++;
            } catch (RuntimeException e) {
                log.warn("T-10 guarantee alert failed ref={} err={}", ref, e.toString());
            }
        }
        return new Result(true, mismatched.size(), 0,
                "mismatched=" + mismatched.size() + " alerted=" + alerted);
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
