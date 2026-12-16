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
 * T-06 分润发放（资金类，FIN-07 / 25 §2.1）。
 *
 * <p>两步且都不动资金：① 为已确认分润单补生成待发账单（{@code PENDING}，
 * 只允许 BANK/OFFSET，禁止转余额）；② 对超期未发放账单落 P1 提醒。
 * <b>禁止自动 markPaid</b>：发放凭证必须来自真实银行/抵扣回单。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class ProfitPayoutJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(ProfitPayoutJobExecutor.class);
    static final String RULE = "PROFIT_BILL_PENDING";

    private final SettleJobMapper jobMapper;
    private final ProfitService profitService;
    private final ObjectProvider<AlertApi> alertApiProvider;

    @Value("${pay.settle.profit-bill-channel:BANK}")
    private String payChannel = "BANK";

    @Value("${pay.settle.profit-overdue-hours:24}")
    private long overdueHours = 24L;

    public ProfitPayoutJobExecutor(SettleJobMapper jobMapper, ProfitService profitService,
                                   ObjectProvider<AlertApi> alertApiProvider) {
        this.jobMapper = jobMapper;
        this.profitService = profitService;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-06";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<Map<String, Object>> confirmed;
        try {
            confirmed = jobMapper.selectProfitConfirmedWithoutBill(200);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "profit bill query failed: " + e);
        }
        int billed = 0;
        int failed = 0;
        for (Map<String, Object> row : confirmed) {
            String tenantId = text(row.get("tenantId"));
            String profitNo = text(row.get("profitNo"));
            try {
                profitService.createBill(tenantId, profitNo, payChannel);
                billed++;
            } catch (RuntimeException e) {
                failed++;
                log.warn("T-06 create profit bill failed tenant={} profitNo={} err={}",
                        tenantId, profitNo, e.toString());
            }
        }
        LocalDateTime before = LocalDateTime.now().minusHours(Math.max(1, overdueHours));
        List<Map<String, Object>> pending;
        try {
            pending = jobMapper.selectProfitBillPending(before, 200);
        } catch (RuntimeException e) {
            return new Result(false, billed, failed + 1, "profit pending query failed: " + e);
        }
        int reminded = 0;
        for (Map<String, Object> row : pending) {
            String billNo = text(row.get("billNo"));
            try {
                AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
                if (billNo != null && alertApi != null && !alertApi.existsOpen(RULE, billNo)) {
                    alertApi.raise(AlertApi.LEVEL_P1, RULE, billNo);
                }
                reminded++;
            } catch (RuntimeException e) {
                log.warn("T-06 pending reminder failed billNo={} err={}", billNo, e.toString());
            }
        }
        if (confirmed.isEmpty() && pending.isEmpty()) {
            return new Result(true, 0, 0, "no confirmed profit without bill / no pending bill");
        }
        return new Result(failed == 0, billed, failed,
                "billsCreated=" + billed + " pendingOverdue=" + pending.size()
                        + " reminded=" + reminded + " (no auto markPaid)");
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
