package com.pay.milipay.recon.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.recon.mapper.ReconJobMapper;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-17 对账结果汇总上报（对账类，§11.1 / 25 §2.2）。
 *
 * <p>按上月聚合已有日批次的 (租户, 渠道) 到月度汇总（{@link ReconService#monthlySummary}），
 * 幂等写入 {@code recon_summary}（batch_no=MONTH:yyyyMM:渠道）。只聚合，不新建对账轮次、
 * 不修改明细/差异；汇总相等不代表无差异，明细级仍由 T-11～T-14 负责。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconMonthlySummaryJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(ReconMonthlySummaryJobExecutor.class);
    private static final DateTimeFormatter YM = DateTimeFormatter.ofPattern("yyyyMM");

    private final ReconJobMapper jobMapper;
    private final ReconService reconService;

    public ReconMonthlySummaryJobExecutor(ReconJobMapper jobMapper, ReconService reconService) {
        this.jobMapper = jobMapper;
        this.reconService = reconService;
    }

    @Override
    public String jobCode() {
        return "T-17";
    }

    @Override
    public Result execute(Integer shardNo) {
        YearMonth month = YearMonth.now().minusMonths(1);
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();
        String ym = month.format(YM);
        List<Map<String, Object>> scopes;
        try {
            scopes = jobMapper.selectMonthTenantChannels(start, end);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "monthly scope query failed: " + e);
        }
        if (scopes.isEmpty()) {
            return new Result(true, 0, 0, "month=" + ym + " no recon batches");
        }
        int upserted = 0;
        int failed = 0;
        for (Map<String, Object> scope : scopes) {
            String tenantId = text(scope.get("tenantId"));
            String channelCode = text(scope.get("channelCode"));
            try {
                List<ReconService.MonthlySummary> summaries =
                        reconService.monthlySummary(tenantId, channelCode, month);
                String batchNo = "MONTH:" + ym + ":" + (channelCode == null ? "NA" : channelCode);
                for (ReconService.MonthlySummary summary : summaries) {
                    jobMapper.upsertMonthlySummary("RSUM" + ym, batchNo, tenantId,
                            summary.mchNo() == null ? "" : summary.mchNo(),
                            summary.platformCnt(), summary.platformAmount(),
                            summary.channelCnt(), summary.channelAmount(),
                            summary.delta(), summary.balanced() ? 1 : 0);
                    upserted++;
                }
            } catch (RuntimeException e) {
                failed++;
                log.warn("T-17 monthly summary failed tenant={} channel={} err={}",
                        tenantId, channelCode, e.toString());
            }
        }
        return new Result(failed == 0, upserted, failed,
                "month=" + ym + " scopes=" + scopes.size() + " summaries=" + upserted
                        + " failed=" + failed);
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
