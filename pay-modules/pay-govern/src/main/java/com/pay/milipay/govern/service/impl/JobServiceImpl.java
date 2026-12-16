package com.pay.milipay.govern.service.impl;

import com.pay.milipay.govern.repository.Query;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.repository.model.JobRecordPO;
import com.pay.milipay.govern.repository.model.JobShardPO;
import com.pay.milipay.govern.repository.JobRecordRepository;
import com.pay.milipay.govern.repository.JobShardRepository;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 定时/运维任务执行记录与重跑纪律（P2-13 核心）。
 *
 * <p>资金类 T-01～T-10 重跑必须双人（操作人≠审批人）；完成 1 小时内二次重跑也要审批；
 * 对账（T-11）只新建轮次、归档/日切类禁止原地重跑。任务本身由 XXL-JOB/调度器执行。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class JobServiceImpl implements JobService {

    private static final Logger log = LoggerFactory.getLogger(JobServiceImpl.class);

    private static final Set<String> NO_RERUN = Set.of(
            "T-11", "T-35", "T-36", "T-37", "T-38");

    private final JobRecordRepository recordMapper;
    private final JobShardRepository shardMapper;

    /** S09：任务重跑操作日志（哈希链公共入口）；未装配（单测）时跳过。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<LogQueryService> logQueryServiceProvider;

    public JobServiceImpl(JobRecordRepository recordMapper, JobShardRepository shardMapper) {
        this.recordMapper = recordMapper;
        this.shardMapper = shardMapper;
    }

    public JobRecordPO start(String jobCode, String operator, Integer shardNo) {
        return start(jobCode, operator, shardNo, "MANUAL");
    }

    public JobRecordPO start(String jobCode, String operator, Integer shardNo, String triggerType) {
        if (jobCode == null || jobCode.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        Long running = recordMapper.selectCount(new Query<JobRecordPO>()
                .eq("job_code", jobCode).eq("status", "RUNNING"));
        if (running != null && running > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "任务已在运行");
        }
        JobRecordPO po = new JobRecordPO();
        po.jobNo = "JB" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.jobCode = jobCode;
        po.shardNo = shardNo;
        // V103（S09 / §15.4.3）：触发方式与操作人落库（调度触发为 SCHEDULED）
        po.operator = operator;
        po.triggerType = triggerType == null || triggerType.isBlank() ? "MANUAL" : triggerType;
        po.rerunCount = 0;
        po.plannedAt = LocalDateTime.now();
        po.startedAt = LocalDateTime.now();
        po.status = "RUNNING";
        recordMapper.insert(po);
        if (shardNo != null) {
            JobShardPO shard = new JobShardPO();
            shard.shardNo = shardNo;
            shard.jobCode = jobCode;
            shard.dimension = "MOD";
            shard.status = "RUNNING";
            shard.lastAt = LocalDateTime.now();
            shardMapper.insert(shard);
        }
        return po;
    }

    public JobRecordPO finish(String jobNo, String status, int total, int fail, int costMs) {
        return finish(jobNo, status, total, fail, costMs, null);
    }

    /** S09：失败原因落库（fail_reason；成功/跳过为空）。 */
    public JobRecordPO finish(String jobNo, String status, int total, int fail, int costMs,
                              String failReason) {
        JobRecordPO po = require(jobNo);
        if (!"RUNNING".equals(po.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION);
        }
        if (!Set.of("SUCCESS", "PARTIAL", "FAILED", "SKIPPED").contains(status)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        po.status = status;
        po.totalCnt = total;
        po.failCnt = fail;
        po.costMs = costMs;
        po.failReason = "FAILED".equals(status) ? failReason : null;
        po.finishedAt = LocalDateTime.now();
        recordMapper.updateById(po);
        return po;
    }

    /**
     * 重跑：新建执行记录（不覆盖历史）。资金类必须双人；1 小时内二次重跑需审批；
     * 对账/归档/日切类禁止原地重跑。
     */
    public JobRecordPO rerun(String jobNo, String operator, String approver, String reason) {
        JobRecordPO origin = require(jobNo);
        if ("RUNNING".equals(origin.status)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "任务运行中不能重跑");
        }
        if (NO_RERUN.contains(origin.jobCode)) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                    "该任务禁止原地重跑（对账新建轮次/归档只补不删）");
        }
        boolean recent = origin.finishedAt != null
                && origin.finishedAt.isAfter(LocalDateTime.now().minusHours(1));
        boolean needApproval = com.pay.milipay.govern.domain.constant.JobRegistry
                .isFinancial(origin.jobCode) || recent;
        if (needApproval) {
            if (approver == null || approver.isBlank() || approver.equals(operator)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "重跑需要不同人审批");
            }
        }
        JobRecordPO po = new JobRecordPO();
        po.jobNo = "JB" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.jobCode = origin.jobCode;
        po.shardNo = origin.shardNo;
        // V103（S09）：重跑也是 MANUAL 触发；操作人与累计重跑次数落库
        po.operator = operator;
        po.triggerType = "MANUAL";
        po.rerunCount = (origin.rerunCount == null ? 0 : origin.rerunCount) + 1;
        po.plannedAt = LocalDateTime.now();
        po.startedAt = LocalDateTime.now();
        po.status = "RUNNING";
        po.rerunOf = origin.jobNo;
        recordMapper.insert(po);
        // S09 / §15.6：任务重跑操作日志（操作人/审批人/原因），失败降级不阻断
        LogQueryService logQueryService = logQueryServiceProvider == null
                ? null : logQueryServiceProvider.getIfAvailable();
        if (logQueryService != null) {
            try {
                logQueryService.appendOpLog("0", operator, "JOB", "RERUN", po.jobNo, null,
                        "任务重跑：" + origin.jobCode + "，原记录 " + origin.jobNo
                                + "，审批人 " + (approver == null ? "-" : approver)
                                + (reason == null || reason.isBlank() ? "" : "，原因 " + reason),
                        null);
            } catch (RuntimeException e) {
                log.warn("job rerun op_log write skipped jobNo={}", po.jobNo, e);
            }
        }
        return po;
    }

    public JobRecordPO require(String jobNo) {
        JobRecordPO po = recordMapper.selectOne(new Query<JobRecordPO>()
                .eq("job_no", jobNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    @Override
    public void assertManualFinishAllowed(String jobNo, String status) {
        JobRecordPO origin = require(jobNo);
        if (com.pay.milipay.govern.domain.constant.JobRegistry.isFinancial(origin.jobCode)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "资金类任务禁止手工起止");
        }
        if (!"FAILED".equals(status) && !"ABORTED".equals(status)) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "手工结束只能落 FAILED/ABORTED");
        }
    }

    @Override
    public com.pay.milipay.common.api.PageResult<com.pay.milipay.govern.controller.dto.JobRecordVo> records(String jobCode,
                                                                      String status, String triggerType,
                                                                      LocalDateTime from, LocalDateTime to,
                                                                      int page, int pageSize) {
        int current = com.pay.milipay.common.api.PageResult.normalizePage(page);
        int size = com.pay.milipay.common.api.PageResult.normalizePageSize(pageSize);
        long total = recordMapper.countFiltered(jobCode, status, triggerType, from, to);
        int offset = (current - 1) * size;
        java.util.List<JobRecordPO> list = recordMapper.selectPage(jobCode, status, triggerType,
                from, to, offset, size);
        java.util.List<com.pay.milipay.govern.controller.dto.JobRecordVo> vos = list.stream()
                .map(com.pay.milipay.govern.controller.dto.JobRecordVo::of).toList();
        return com.pay.milipay.common.api.PageResult.of(vos, total,
                (long) current * size < total);
    }
}
