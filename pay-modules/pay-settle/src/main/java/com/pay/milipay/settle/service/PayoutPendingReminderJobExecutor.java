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
 * T-05 划付执行提醒（资金类，§10.7 / 08）。
 *
 * <p><b>只提醒、绝不自动放款</b>：扫描待复核划付单与已确认但无划付单的结算单，
 * 落 P1 提醒给人工双人复核后执行。划付必须人工执行（代操作接口返回 70300007），
 * 定时任务不得调用 {@code submit}/{@code markPaid}。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class PayoutPendingReminderJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(PayoutPendingReminderJobExecutor.class);
    static final String RULE_PAYOUT = "PAYOUT_PENDING_MANUAL";
    static final String RULE_SETTLE = "SETTLE_CONFIRMED_NO_PAYOUT";

    private final SettleJobMapper jobMapper;
    private final ObjectProvider<AlertApi> alertApiProvider;

    @Value("${pay.settle.payout-overdue-hours:24}")
    private long overdueHours = 24L;

    public PayoutPendingReminderJobExecutor(SettleJobMapper jobMapper,
                                            ObjectProvider<AlertApi> alertApiProvider) {
        this.jobMapper = jobMapper;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-05";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDateTime before = LocalDateTime.now().minusHours(Math.max(1, overdueHours));
        List<Map<String, Object>> payouts;
        List<Map<String, Object>> settles;
        try {
            payouts = jobMapper.selectPayoutPending(before, 200);
            settles = jobMapper.selectSettleConfirmedWithoutPayout(200);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "payout pending query failed: " + e);
        }
        int reminded = 0;
        for (Map<String, Object> row : payouts) {
            reminded += raise(RULE_PAYOUT, text(row.get("payoutNo")));
        }
        for (Map<String, Object> row : settles) {
            reminded += raise(RULE_SETTLE, text(row.get("settleNo")));
        }
        if (payouts.isEmpty() && settles.isEmpty()) {
            return new Result(true, 0, 0, "no payout pending review (no auto submit)");
        }
        return new Result(true, reminded, 0,
                "payoutPending=" + payouts.size() + " settleNoPayout=" + settles.size()
                        + " reminded=" + reminded + " (no auto payout)");
    }

    private int raise(String rule, String ref) {
        if (ref == null) {
            return 0;
        }
        try {
            AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
            if (alertApi != null && !alertApi.existsOpen(rule, ref)) {
                alertApi.raise(AlertApi.LEVEL_P1, rule, ref);
            }
            return 1;
        } catch (RuntimeException e) {
            log.warn("T-05 reminder failed rule={} ref={} err={}", rule, ref, e.toString());
            return 0;
        }
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
