package com.pay.milipay.recon.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.repository.ReconDiffRepository;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * S08 / T-14：差异入池核查。
 *
 * <p>差异池即 {@code recon_diff}（OPEN/HANDLING 为未处置）；本执行器统计昨日新增
 * 未处置差异并告警，24 小时自动终态仍由既有 T-15/autoCloseExpired 负责。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconDiffPoolJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(ReconDiffPoolJobExecutor.class);
    private static final String RULE = "RECON_DIFF_OPEN";

    private final ReconDiffRepository diffRepository;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public ReconDiffPoolJobExecutor(ReconDiffRepository diffRepository,
                                    ObjectProvider<AlertApi> alertApiProvider) {
        this.diffRepository = diffRepository;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-14";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDateTime from = LocalDate.now().minusDays(1).atStartOfDay();
        LocalDateTime to = from.plusDays(1);
        List<ReconDiffPO> open = diffRepository.selectList(new Query<ReconDiffPO>()
                .eq("status", "OPEN").ge("created_at", from).lt("created_at", to));
        if (!open.isEmpty()) {
            raise(open.size(), from.toLocalDate().toString());
        }
        log.info("recon diff pool date={} open={}", from.toLocalDate(), open.size());
        return new Result(true, open.size(), 0, "OPEN_DIFFS=" + open.size());
    }

    private void raise(int count, String date) {
        AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
        if (alertApi == null) {
            return;
        }
        try {
            String ref = "RECON:" + date;
            if (!alertApi.existsOpen(RULE, ref)) {
                alertApi.raise(AlertApi.LEVEL_P2, RULE, ref);
            }
        } catch (RuntimeException e) {
            log.warn("recon diff alert failed date={} err={}", date, e.getMessage());
        }
    }
}
