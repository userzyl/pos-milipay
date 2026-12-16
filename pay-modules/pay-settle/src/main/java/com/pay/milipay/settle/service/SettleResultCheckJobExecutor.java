package com.pay.milipay.settle.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.settle.mapper.SettleJobMapper;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-04 结算结果核对（资金类，§10 / 25 §2.1）。
 *
 * <p>按账期取结算单，用 {@link SettleDerivationService} 重新派生五项并逐字段比对。
 * 不一致落 P0 告警并按结算单号去重；本任务<b>只读核对</b>，不修改结算单、不冲正。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SettleResultCheckJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(SettleResultCheckJobExecutor.class);
    static final String RULE = "SETTLE_RESULT_MISMATCH";
    private static final DateTimeFormatter BASIC = DateTimeFormatter.BASIC_ISO_DATE;

    private final SettleJobMapper jobMapper;
    private final SettleDerivationService derivationService;
    private final ObjectProvider<AlertApi> alertApiProvider;

    @Value("${pay.settle.check-days-back:1}")
    private long daysBack = 1L;

    public SettleResultCheckJobExecutor(SettleJobMapper jobMapper,
                                        SettleDerivationService derivationService,
                                        ObjectProvider<AlertApi> alertApiProvider) {
        this.jobMapper = jobMapper;
        this.derivationService = derivationService;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-04";
    }

    @Override
    public Result execute(Integer shardNo) {
        String period = LocalDate.now().minusDays(Math.max(1, daysBack)).format(BASIC);
        List<Map<String, Object>> orders;
        try {
            orders = jobMapper.selectSettleOrdersForCheck(period, 500);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "settle check query failed: " + e);
        }
        if (orders.isEmpty()) {
            return new Result(true, 0, 0, "period=" + period + " no settle orders to check");
        }
        int checked = 0;
        int mismatched = 0;
        for (Map<String, Object> order : orders) {
            String settleNo = text(order.get("settleNo"));
            String tenantId = text(order.get("tenantId"));
            String mchNo = text(order.get("mchNo"));
            try {
                SettleDerivationService.Derived derived = derivationService.derive(tenantId, mchNo, period);
                if (!matches(order, derived)) {
                    mismatched++;
                    raise(settleNo);
                }
                checked++;
            } catch (RuntimeException e) {
                mismatched++;
                log.warn("T-04 settle check failed settleNo={} err={}", settleNo, e.toString());
                raise(settleNo);
            }
        }
        return new Result(mismatched == 0, checked, mismatched,
                "period=" + period + " checked=" + checked + " mismatched=" + mismatched);
    }

    private static boolean matches(Map<String, Object> order, SettleDerivationService.Derived derived) {
        return num(order.get("gross")) == derived.gross()
                && num(order.get("fee")) == derived.fee()
                && num(order.get("refundAmt")) == derived.refundAmt()
                && num(order.get("splitAmount")) == derived.splitAmt()
                && num(order.get("penaltyAndArrears")) == derived.penaltyAndArrears();
    }

    private void raise(String settleNo) {
        if (settleNo == null) {
            return;
        }
        try {
            AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
            if (alertApi != null && !alertApi.existsOpen(RULE, settleNo)) {
                alertApi.raise("P0", RULE, settleNo);
            }
        } catch (RuntimeException e) {
            log.warn("T-04 mismatch alert failed settleNo={} err={}", settleNo, e.toString());
        }
    }

    private static long num(Object value) {
        return value instanceof Number n ? n.longValue() : 0L;
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
