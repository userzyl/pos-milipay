package com.pay.milipay.settle.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.settle.mapper.SettleJobMapper;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-03 分账执行/重试（资金类，§10.2）。
 *
 * <p>扫描 FAILED 与长期 PROCESSING 的分账单，逐笔委托 {@link SplitService#retry}：
 * 先查渠道，只有渠道明确失败才用同一 splitNo 重发；未知/处理中保持原状。
 * 单笔失败只计数，不中断其它分账单，也不自动冲正。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SplitRetryJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(SplitRetryJobExecutor.class);

    private final SettleJobMapper jobMapper;
    private final SplitService splitService;

    @Value("${pay.settle.split-retry-minutes:15}")
    private long retryMinutes = 15L;

    public SplitRetryJobExecutor(SettleJobMapper jobMapper, SplitService splitService) {
        this.jobMapper = jobMapper;
        this.splitService = splitService;
    }

    @Override
    public String jobCode() {
        return "T-03";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDateTime before = LocalDateTime.now().minusMinutes(Math.max(1, retryMinutes));
        List<Map<String, Object>> rows;
        try {
            rows = jobMapper.selectSplitRetryable(before, 200);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "split retry query failed: " + e);
        }
        if (rows.isEmpty()) {
            return new Result(true, 0, 0, "no failed/processing split before " + before);
        }
        int done = 0;
        int failed = 0;
        for (Map<String, Object> row : rows) {
            String tenantId = text(row.get("tenantId"));
            String splitNo = text(row.get("splitNo"));
            try {
                splitService.retry(tenantId, splitNo);
                done++;
            } catch (RuntimeException e) {
                failed++;
                log.warn("T-03 split retry failed tenant={} splitNo={} err={}", tenantId, splitNo, e.toString());
            }
        }
        return new Result(failed == 0, done, failed,
                "checked=" + rows.size() + " handled=" + done + " failed=" + failed);
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
