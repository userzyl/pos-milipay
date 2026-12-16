package com.pay.milipay.govern.service.impl;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.isolation.context.TenantContext;
import com.pay.milipay.isolation.context.TenantPrincipal;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.JobRecordRepository;
import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.repository.model.JobRecordPO;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/** 任务执行编排：按 jobCode 找执行器，写 job_record；无执行器显式失败；连续 2 败告警。 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class JobExecutionServiceImpl implements JobExecutionService {

    private static final Logger log = LoggerFactory.getLogger(JobExecutionServiceImpl.class);
    /** §15.4.4 L3276：连续 2 次失败即 P0 告警。 */
    private static final String RULE_JOB_FAILED = "JOB_FAILED";

    private final JobService jobService;
    private final Map<String, JobExecutor> executors;
    private final PlaceholderJobExecutor placeholder;
    private final JobRecordRepository recordRepository;
    private final ObjectProvider<AlertApi> alertApiProvider;
    private final ObjectProvider<com.pay.milipay.contracts.govern.DualConfirmationApi>
            dualConfirmationProvider;
    /** S09：任务手工执行/重跑操作日志（哈希链公共入口）；未装配（单测）时跳过。 */
    private final org.springframework.beans.factory.ObjectProvider<LogQueryService>
            logQueryServiceProvider;

    public JobExecutionServiceImpl(JobService jobService, List<JobExecutor> executorList) {
        this(jobService, executorList, null, null, null, null, null);
    }

    public JobExecutionServiceImpl(JobService jobService, List<JobExecutor> executorList,
                                   PlaceholderJobExecutor placeholder) {
        this(jobService, executorList, placeholder, null, null, null, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public JobExecutionServiceImpl(JobService jobService, List<JobExecutor> executorList,
                                   PlaceholderJobExecutor placeholder,
                                   JobRecordRepository recordRepository,
                                   ObjectProvider<AlertApi> alertApiProvider,
                                   ObjectProvider<com.pay.milipay.contracts.govern.DualConfirmationApi>
                                           dualConfirmationProvider,
                                   org.springframework.beans.factory.ObjectProvider<LogQueryService>
                                           logQueryServiceProvider) {
        this.jobService = jobService;
        this.placeholder = placeholder;
        this.recordRepository = recordRepository;
        this.alertApiProvider = alertApiProvider;
        this.dualConfirmationProvider = dualConfirmationProvider;
        this.logQueryServiceProvider = logQueryServiceProvider;
        Map<String, JobExecutor> map = new LinkedHashMap<>();
        executorList.forEach(e -> map.put(e.jobCode(), e));
        this.executors = Map.copyOf(map);
    }

    @Override
    public JobRecordPO execute(String jobCode, String operator, Integer shardNo) {
        return execute(jobCode, operator, shardNo, null, false);
    }

    @Override
    public JobRecordPO execute(String jobCode, String operator, Integer shardNo,
                               Long confirmationId) {
        return execute(jobCode, operator, shardNo, confirmationId, true);
    }

    private JobRecordPO execute(String jobCode, String operator, Integer shardNo,
                                Long confirmationId, boolean manual) {
        // M07：资金类任务的人工触发必须由两个不同登录会话的人完成；调度触发不受影响。
        if (manual && com.pay.milipay.govern.domain.constant.JobRegistry.isFinancial(jobCode)) {
            com.pay.milipay.contracts.govern.DualConfirmationApi api =
                    dualConfirmationProvider == null ? null : dualConfirmationProvider.getIfAvailable();
            if (api == null) {
                throw new com.pay.milipay.common.error.BizException(
                        com.pay.milipay.common.error.CommonErrorCode.DEPENDENCY_UNAVAILABLE,
                        "双人确认服务未装配，禁止人工执行资金类任务");
            }
            String bizKey = "JOB_EXECUTE:" + jobCode + ":"
                    + java.time.LocalDateTime.now().format(
                            java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHH"));
            api.assertConfirmed("JOB_EXECUTE", bizKey, confirmationId, operator);
        }
        // SEC-01：定时任务以平台域运行，避免闸四在无租户上下文的 Job 表查询上 fail-closed。
        TenantContext.set(TenantPrincipal.platform(operator == null ? "SYSTEM" : operator));
        try {
            // V103（S09 / §15.4.3）：触发方式落库——人工触发 MANUAL，调度触发 SCHEDULED
            JobRecordPO record = jobService.start(jobCode, operator, shardNo,
                    manual ? "MANUAL" : "SCHEDULED");
            JobExecutor executor = executors.get(jobCode);
            long start = System.nanoTime();
            JobRecordPO result;
            if (executor == null) {
                if (placeholder == null) {
                    result = finish(record, "FAILED", 0, 0, 0, "未装配执行器");
                } else {
                    JobExecutor.Result placeholderResult = placeholder.execute(jobCode, shardNo);
                    int cost = (int) ((System.nanoTime() - start) / 1_000_000L);
                    result = finish(record, "FAILED", placeholderResult.total(),
                            placeholderResult.fail(), cost, placeholderResult.message());
                }
            } else {
                try {
                    JobExecutor.Result jobResult = executor.execute(shardNo);
                    int cost = (int) ((System.nanoTime() - start) / 1_000_000L);
                    result = finish(record, jobResult.success() ? "SUCCESS" : "FAILED",
                            jobResult.total(), jobResult.fail(), cost,
                            jobResult.success() ? null : jobResult.message());
                } catch (RuntimeException e) {
                    int cost = (int) ((System.nanoTime() - start) / 1_000_000L);
                    result = finish(record, "FAILED", 0, 1, cost, e.getClass().getSimpleName()
                            + (e.getMessage() == null ? "" : ": " + e.getMessage()));
                }
            }
            if (manual) {
                // S09 / §15.6：任务手工执行操作日志（操作人/动作/对象/摘要），失败降级不阻断
                opLog(operator, "EXECUTE", record.jobNo, jobCode + " 手工执行：" + result.status
                        + (result.failReason == null ? "" : "，原因 " + result.failReason));
            }
            if (com.pay.milipay.govern.domain.constant.JobRegistry.isFinancial(jobCode)) {
                // §15.6.1：资金类任务额外写一条 FUND_OP（批次=执行号，条数/失败数可核对；
                // 影响金额由执行器写入结算/划付单后回查，本处不伪造 amount）。
                opLogFinancial(operator, record.jobNo, jobCode, result.status, result.totalCnt,
                        result.failCnt, result.costMs);
            }
            return result;
        } finally {
            TenantContext.clear();
        }
    }

    /** S09：任务手工执行/重跑操作日志（带哈希链）；写失败降级留痕，不阻断任务执行。 */
    private void opLog(String operator, String action, String targetRef, String summary) {
        LogQueryService logQueryService = logQueryServiceProvider == null
                ? null : logQueryServiceProvider.getIfAvailable();
        if (logQueryService == null) {
            return;
        }
        try {
            logQueryService.appendOpLog("0", operator == null ? "SYSTEM" : operator, "JOB",
                    action, targetRef, null, summary, null);
        } catch (RuntimeException e) {
            log.warn("job op_log write skipped target={}", targetRef, e);
        }
    }

    /** 资金类任务执行日志：module=FUND 命中日志中心 FUND_OP 类别。 */
    private void opLogFinancial(String operator, String jobNo, String jobCode, String status,
                                Integer total, Integer fail, Integer costMs) {
        LogQueryService logQueryService = logQueryServiceProvider == null
                ? null : logQueryServiceProvider.getIfAvailable();
        if (logQueryService == null) {
            return;
        }
        String summary = "{\"jobCode\":\"" + jobCode + "\",\"batchNo\":\"" + jobNo
                + "\",\"status\":\"" + status + "\",\"total\":" + (total == null ? 0 : total)
                + ",\"fail\":" + (fail == null ? 0 : fail)
                + ",\"costMs\":" + (costMs == null ? 0 : costMs) + "}";
        try {
            logQueryService.appendOpLog("0", operator == null ? "SYSTEM" : operator, "FUND",
                    "FUND_JOB_EXECUTE", jobNo, null, summary, null);
        } catch (RuntimeException e) {
            log.warn("fund job op_log write skipped target={}", jobNo, e);
        }
    }

    private JobRecordPO finish(JobRecordPO record, String status, int total, int fail, int cost,
                               String failReason) {
        JobRecordPO finished = jobService.finish(record.jobNo, status, total, fail, cost, failReason);
        if ("FAILED".equals(status)) {
            alertOnConsecutiveFailure(record.jobCode);
        }
        return finished;
    }

    /**
     * 连续失败告警：同 jobCode 最近两条都是 FAILED 才告警，并按 (规则, 任务) 去重。
     * 告警链路故障不得影响任务执行结果，异常只记日志。
     */
    private void alertOnConsecutiveFailure(String jobCode) {
        if (recordRepository == null || jobCode == null) {
            return;
        }
        try {
            List<JobRecordPO> last = recordRepository.selectList(new Query<JobRecordPO>()
                    .eq("job_code", jobCode)
                    .in("status", List.of("SUCCESS", "FAILED"))
                    .orderByDesc("id")
                    .last("LIMIT 2"));
            if (last.size() < 2
                    || !"FAILED".equals(last.get(0).status)
                    || !"FAILED".equals(last.get(1).status)) {
                return;
            }
            AlertApi alertApi = alertApiProvider == null ? null : alertApiProvider.getIfAvailable();
            if (alertApi == null || alertApi.existsOpen(RULE_JOB_FAILED, jobCode)) {
                return;
            }
            alertApi.raise("P0", RULE_JOB_FAILED, jobCode);
        } catch (RuntimeException e) {
            log.warn("job failure alert skipped jobCode={}", jobCode, e);
        }
    }
}
