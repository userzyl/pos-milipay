package com.pay.milipay.settle.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.settle.mapper.SettleJobMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-02 结算复核提醒（资金类，25 §2.1）。
 *
 * <p>扫描超过阈值仍未复核的 {@code CALCULATED} 结算单，按单号去重落 P1 提醒。
 * <b>只提醒不自动确认</b>：复核是资金闸门，自动确认等于平台替人放款。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SettleReviewReminderJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(SettleReviewReminderJobExecutor.class);
    static final String RULE = "SETTLE_REVIEW_OVERDUE";

    private final SettleJobMapper jobMapper;
    private final ObjectProvider<AlertApi> alertApiProvider;

    @Value("${pay.settle.review-overdue-hours:2}")
    private long overdueHours = 2L;

    public SettleReviewReminderJobExecutor(SettleJobMapper jobMapper,
                                           ObjectProvider<AlertApi> alertApiProvider) {
        this.jobMapper = jobMapper;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-02";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDateTime before = LocalDateTime.now().minusHours(Math.max(1, overdueHours));
        List<Map<String, Object>> due;
        try {
            due = jobMapper.selectReviewDueSettles(before, 200);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "review due query failed: " + e);
        }
        int reminded = 0;
        for (Map<String, Object> row : due) {
            String settleNo = text(row.get("settleNo"));
            if (settleNo == null) {
                continue;
            }
            try {
                AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
                if (alertApi != null && !alertApi.existsOpen(RULE, settleNo)) {
                    alertApi.raise(AlertApi.LEVEL_P1, RULE, settleNo);
                }
                reminded++;
            } catch (RuntimeException e) {
                log.warn("T-02 review reminder failed settleNo={} err={}", settleNo, e.toString());
            }
        }
        if (due.isEmpty()) {
            return new Result(true, 0, 0, "no settle waiting review before " + before);
        }
        return new Result(true, reminded, 0, "reminded=" + reminded + " (no auto confirmation)");
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
