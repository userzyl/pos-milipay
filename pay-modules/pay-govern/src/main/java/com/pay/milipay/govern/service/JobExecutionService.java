package com.pay.milipay.govern.service;

import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.govern.entity.JobRecordPO;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 任务执行编排：按 jobCode 找执行器，写 job_record；无执行器显式失败。 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class JobExecutionService {

    private final JobService jobService;
    private final Map<String, JobExecutor> executors;

    public JobExecutionService(JobService jobService, List<JobExecutor> executorList) {
        this.jobService = jobService;
        Map<String, JobExecutor> map = new LinkedHashMap<>();
        executorList.forEach(e -> map.put(e.jobCode(), e));
        this.executors = Map.copyOf(map);
    }

    public JobRecordPO execute(String jobCode, String operator, Integer shardNo) {
        JobRecordPO record = jobService.start(jobCode, operator, shardNo);
        JobExecutor executor = executors.get(jobCode);
        if (executor == null) {
            return jobService.finish(record.jobNo, "FAILED", 0, 0, 0);
        }
        long start = System.nanoTime();
        try {
            JobExecutor.Result result = executor.execute(shardNo);
            int cost = (int) ((System.nanoTime() - start) / 1_000_000L);
            return jobService.finish(record.jobNo, result.success() ? "SUCCESS" : "FAILED",
                    result.total(), result.fail(), cost);
        } catch (RuntimeException e) {
            int cost = (int) ((System.nanoTime() - start) / 1_000_000L);
            return jobService.finish(record.jobNo, "FAILED", 0, 1, cost);
        }
    }
}
