package com.pay.milipay.recon.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.recon.repository.Query;
import com.pay.milipay.recon.repository.ReconFileRepository;
import com.pay.milipay.recon.repository.model.ReconFilePO;
import java.time.LocalDate;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * S08 / T-12：对账单解析结果核查。
 *
 * <p>T-11 已"拉取即解析"（{@code registerAndParse}），本执行器负责对账前核查：
 * 昨日账单文件中状态 FAILED 的逐条告警并计失败，避免"文件到了但解析失败"被静默忽略。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class ReconParseCheckJobExecutor implements JobExecutor {

    private static final Logger log = LoggerFactory.getLogger(ReconParseCheckJobExecutor.class);
    private static final String RULE = "RECON_BILL_PARSE_FAILED";

    private final ReconFileRepository fileRepository;
    private final ObjectProvider<AlertApi> alertApiProvider;

    public ReconParseCheckJobExecutor(ReconFileRepository fileRepository,
                                      ObjectProvider<AlertApi> alertApiProvider) {
        this.fileRepository = fileRepository;
        this.alertApiProvider = alertApiProvider;
    }

    @Override
    public String jobCode() {
        return "T-12";
    }

    @Override
    public Result execute(Integer shardNo) {
        LocalDate date = LocalDate.now().minusDays(1);
        List<ReconFilePO> failed = fileRepository.selectList(new Query<ReconFilePO>()
                .eq("settle_date", date).eq("status", "FAILED"));
        int fail = 0;
        StringBuilder notes = new StringBuilder();
        for (ReconFilePO file : failed) {
            fail++;
            notes.append(file.channelCode).append(':').append(file.fileNo).append(';');
            raise(file);
        }
        log.info("recon parse check date={} failed={}", date, fail);
        return new Result(fail == 0, failed.size(), fail, notes.toString());
    }

    private void raise(ReconFilePO file) {
        AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
        if (alertApi == null) {
            return;
        }
        try {
            if (!alertApi.existsOpen(RULE, file.fileNo)) {
                alertApi.raise(AlertApi.LEVEL_P1, RULE, file.fileNo);
            }
        } catch (RuntimeException e) {
            log.warn("recon parse alert failed file={} err={}", file.fileNo, e.getMessage());
        }
    }
}
