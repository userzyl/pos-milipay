package com.pay.milipay.recon.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.recon.mapper.ReconJobMapper;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * T-15 差异归属检查（对账类，18T / 25 §2.2）。
 *
 * <p>扫描 OPEN/HANDLING 且 owner 空缺的差异，按批次落 P1 告警。owner 空缺 > 0 时
 * 不得自动关闭或忽略——没有负责人的差异等于没人认账。本任务只检查归属，不改金额/状态。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconOwnerCheckJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(ReconOwnerCheckJobExecutor.class);
    static final String RULE = "RECON_DIFF_OWNER_MISSING";

    private final ReconJobMapper jobMapper;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public ReconOwnerCheckJobExecutor(ReconJobMapper jobMapper,
                                      ObjectProvider<AlertApi> alertApiProvider) {
        this.jobMapper = jobMapper;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-15";
    }

    @Override
    public Result execute(Integer shardNo) {
        List<Map<String, Object>> missing;
        try {
            missing = jobMapper.selectOwnerMissing(1000);
        } catch (RuntimeException e) {
            return new Result(false, 0, 0, "owner missing query failed: " + e);
        }
        if (missing.isEmpty()) {
            return new Result(true, 0, 0, "no recon diff without owner");
        }
        int alerted = 0;
        for (Map<String, Object> row : missing) {
            String batchNo = text(row.get("batchNo"));
            try {
                AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
                if (batchNo != null && alertApi != null && !alertApi.existsOpen(RULE, batchNo)) {
                    alertApi.raise(AlertApi.LEVEL_P1, RULE, batchNo);
                }
                alerted++;
            } catch (RuntimeException e) {
                log.warn("T-15 owner missing alert failed batch={} err={}", batchNo, e.toString());
            }
        }
        return new Result(true, missing.size(), 0,
                "ownerMissing=" + missing.size() + " batchesAlerted=" + alerted);
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
