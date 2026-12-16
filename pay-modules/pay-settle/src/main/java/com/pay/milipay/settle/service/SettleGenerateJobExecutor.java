package com.pay.milipay.settle.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.settle.mapper.SettleJobMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-01 结算单生成（资金类，§10 / 25 §2.1）。
 *
 * <p>按前一日账期扫描有分录的 (租户, 商户)，委托 {@link SettleService#deriveAndCalculateByTiming}
 * 派生并生成 {@code CALCULATED} 结算单。生成不自动复核、不自动划付；单条失败隔离，
 * 失败原因进执行摘要，不伪造成功。幂等由 settle_order(tenant, mch, period, cycle) 保证。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SettleGenerateJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(SettleGenerateJobExecutor.class);
    private static final DateTimeFormatter BASIC = DateTimeFormatter.BASIC_ISO_DATE;

    private final SettleJobMapper jobMapper;
    private final SettleService settleService;

    /** 结算周期口径（D1/T1 由 SettlementTiming 判定；此处仅落库标识）。 */
    @Value("${pay.settle.job-cycle:D1}")
    private String cycle = "D1";

    public SettleGenerateJobExecutor(SettleJobMapper jobMapper, SettleService settleService) {
        this.jobMapper = jobMapper;
        this.settleService = settleService;
    }

    @Override
    public String jobCode() {
        return "T-01";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDate tradeDate = LocalDate.now().minusDays(1);
        String period = tradeDate.format(BASIC);
        LocalDateTime start = tradeDate.atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        List<Map<String, Object>> scopes;
        try {
            scopes = jobMapper.selectSettleScopes(start, end);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "settle scopes query failed: " + e);
        }
        if (scopes.isEmpty()) {
            return new Result(true, 0, 0, "period=" + period + " no billable scopes");
        }
        int done = 0;
        int failed = 0;
        String firstError = null;
        for (Map<String, Object> scope : scopes) {
            String tenantId = text(scope.get("tenantId"));
            String mchNo = text(scope.get("mchNo"));
            try {
                settleService.deriveAndCalculateByTiming(tenantId, period, cycle, mchNo, null,
                        tradeDate, LocalDate.now());
                done++;
            } catch (RuntimeException e) {
                failed++;
                if (firstError == null) {
                    firstError = tenantId + "/" + mchNo + ": " + e.getMessage();
                }
                log.warn("T-01 settle generate failed tenant={} mch={} err={}", tenantId, mchNo, e.toString());
            }
        }
        String message = "period=" + period + " generated=" + done + " failed=" + failed
                + (firstError == null ? "" : " firstError=" + firstError);
        return new Result(failed == 0, done, failed, message);
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
