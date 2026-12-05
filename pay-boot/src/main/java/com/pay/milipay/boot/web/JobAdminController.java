package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.govern.entity.JobRecordPO;
import com.pay.milipay.govern.service.JobRegistry;
import com.pay.milipay.govern.service.JobService;
import com.pay.milipay.govern.service.JobExecutionService;
import com.pay.milipay.isolation.context.DataScope;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 任务定义/执行/重跑（平台域，P2-13）。执行器接入 XXL-JOB 前只提供登记与纪律校验。 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class JobAdminController {

    public record StartRequest(String jobCode, Integer shardNo) {
    }

    public record FinishRequest(String jobNo, String status, int total, int fail, int costMs) {
    }

    public record RerunRequest(String jobNo, String approver, String reason) {
    }

    private final JobService jobService;
    private final JobExecutionService executionService;

    public JobAdminController(JobService jobService, JobExecutionService executionService) {
        this.jobService = jobService;
        this.executionService = executionService;
    }

    public record ExecuteRequest(String jobCode, Integer shardNo) {
    }

    @PostMapping("/v1/admin/job/execute")
    public Result<JobRecordPO> execute(@RequestBody ExecuteRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.jobCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(executionService.execute(request.jobCode(), claims.accountId(), request.shardNo()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/job/definitions")
    public Result<List<JobRegistry.Definition>> definitions() {
        requirePlatform();
        return Result.ok(JobRegistry.all(), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/job/start")
    public Result<JobRecordPO> start(@RequestBody StartRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.jobCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(jobService.start(request.jobCode(), claims.accountId(), request.shardNo()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/job/finish")
    public Result<JobRecordPO> finish(@RequestBody FinishRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(jobService.finish(request.jobNo(), request.status(), request.total(),
                request.fail(), request.costMs()), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/job/rerun")
    public Result<JobRecordPO> rerun(@RequestBody RerunRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(jobService.rerun(request.jobNo(), claims.accountId(),
                request.approver(), request.reason()), TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
