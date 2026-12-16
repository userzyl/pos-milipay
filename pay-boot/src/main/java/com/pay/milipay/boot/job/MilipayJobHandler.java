package com.pay.milipay.boot.job;

import com.pay.milipay.govern.repository.model.JobRecordPO;
import com.pay.milipay.govern.service.JobExecutionService;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.handler.annotation.XxlJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 调度中心到治理域的桥：一个 {@code milipayJob} 处理器，任务参数即 jobCode。
 *
 * <p>参数格式：{@code T-SETTLE-PAYIN} 或 {@code T-SETTLE-PAYIN#0}（#后为分片号）。
 * 执行结果写 job_record；失败/无执行器时让调度中心看到失败，便于告警与重试。</p>
 */
@Component
@ConditionalOnProperty(prefix = "pay.job.xxl", name = "enabled", havingValue = "true")
public class MilipayJobHandler {

    private static final Logger log = LoggerFactory.getLogger(MilipayJobHandler.class);
    public static final String HANDLER_NAME = "milipayJob";

    private final ObjectProvider<JobExecutionService> jobExecutionService;

    public MilipayJobHandler(ObjectProvider<JobExecutionService> jobExecutionService) {
        this.jobExecutionService = jobExecutionService;
    }

    @XxlJob(HANDLER_NAME)
    public void run() {
        String param = XxlJobHelper.getJobParam();
        String jobCode = param == null ? "" : param.trim();
        if (jobCode.isEmpty()) {
            XxlJobHelper.handleFail("jobParam 必须为 jobCode，如 T-SETTLE-PAYIN");
            return;
        }
        Integer shardNo = null;
        int hash = jobCode.indexOf('#');
        if (hash > 0) {
            String shard = jobCode.substring(hash + 1).trim();
            jobCode = jobCode.substring(0, hash).trim();
            try {
                shardNo = Integer.valueOf(shard);
            } catch (NumberFormatException e) {
                XxlJobHelper.handleFail("分片号非法: " + shard);
                return;
            }
        }
        try {
            JobExecutionService service = jobExecutionService.getIfAvailable();
            if (service == null) {
                XxlJobHelper.handleFail("治理域未启用（pay.govern.enabled=false），无法执行 " + jobCode);
                return;
            }
            JobRecordPO record = service.execute(jobCode, "XXL-JOB", shardNo);
            String message = "jobCode=" + jobCode + " jobNo=" + record.jobNo + " status=" + record.status;
            log.info("xxl-job 执行完成 {}", message);
            if ("SUCCESS".equals(record.status)) {
                XxlJobHelper.handleSuccess(message);
            } else {
                XxlJobHelper.handleFail(message);
            }
        } catch (RuntimeException e) {
            log.warn("xxl-job 执行异常 jobCode={}", jobCode, e);
            XxlJobHelper.handleFail("jobCode=" + jobCode + " err=" + e.getMessage());
        }
    }
}
