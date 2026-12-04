package com.pay.milipay.govern.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.entity.JobRecordPO;
import com.pay.milipay.govern.entity.JobShardPO;
import com.pay.milipay.govern.mapper.JobRecordMapper;
import com.pay.milipay.govern.mapper.JobShardMapper;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;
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
public class JobService {

    private static final Set<String> FUND_JOBS = Set.of(
            "T-01", "T-02", "T-03", "T-04", "T-05", "T-06", "T-07", "T-08", "T-09", "T-10");
    private static final Set<String> NO_RERUN = Set.of(
            "T-11", "T-35", "T-36", "T-37", "T-38");

    private final JobRecordMapper recordMapper;
    private final JobShardMapper shardMapper;

    public JobService(JobRecordMapper recordMapper, JobShardMapper shardMapper) {
        this.recordMapper = recordMapper;
        this.shardMapper = shardMapper;
    }

    public JobRecordPO start(String jobCode, String operator, Integer shardNo) {
        if (jobCode == null || jobCode.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        Long running = recordMapper.selectCount(new QueryWrapper<JobRecordPO>()
                .eq("job_code", jobCode).eq("status", "RUNNING"));
        if (running != null && running > 0) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "任务已在运行");
        }
        JobRecordPO po = new JobRecordPO();
        po.jobNo = "JB" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.jobCode = jobCode;
        po.shardNo = shardNo;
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
        boolean needApproval = FUND_JOBS.contains(origin.jobCode) || recent;
        if (needApproval) {
            if (approver == null || approver.isBlank() || approver.equals(operator)) {
                throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "重跑需要不同人审批");
            }
        }
        JobRecordPO po = new JobRecordPO();
        po.jobNo = "JB" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.jobCode = origin.jobCode;
        po.shardNo = origin.shardNo;
        po.plannedAt = LocalDateTime.now();
        po.startedAt = LocalDateTime.now();
        po.status = "RUNNING";
        po.rerunOf = origin.jobNo;
        recordMapper.insert(po);
        return po;
    }

    public JobRecordPO require(String jobNo) {
        JobRecordPO po = recordMapper.selectOne(new QueryWrapper<JobRecordPO>()
                .eq("job_no", jobNo).last("LIMIT 1"));
        if (po == null) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }
}
