package com.pay.milipay.govern.controller.admin;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.govern.controller.dto.JobRecordVo;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.govern.domain.constant.JobRegistry;
import com.pay.milipay.govern.service.JobService;
import com.pay.milipay.govern.service.JobDefinitionService;
import com.pay.milipay.govern.service.JobExecutionService;
import com.pay.milipay.isolation.context.DataScope;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.pay.milipay.govern.controller.dto.*;

/** 任务定义/执行/重跑（平台域，P2-13）。执行器接入 XXL-JOB 前只提供登记与纪律校验。 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class JobAdminController {

    private final JobService jobService;
    private final JobExecutionService executionService;
    private final JobDefinitionService definitionService;

    public JobAdminController(JobService jobService, JobExecutionService executionService,
                              JobDefinitionService definitionService) {
        this.jobService = jobService;
        this.executionService = executionService;
        this.definitionService = definitionService;
    }

    @PostMapping("/v1/admin/job/execute")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_EXECUTE)
    public Result<JobRecordVo> execute(@RequestBody ExecuteRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.jobCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(JobRecordVo.of(executionService.execute(request.jobCode(),
                        claims.accountId(), request.shardNo(), request.confirmationId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * 任务定义列表。
     *
     * <p>改由 {@code job_definition} 表提供（§15.4.2 / AUD-15）；表未初始化时回落到
     * 程序内静态登记，保证 CI 无库环境与旧部署仍可读（升级期双读）。</p>
     */
    @GetMapping("/v1/admin/job/definitions")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_READ)
    public Result<List<JobDefinitionService.JobDefView>> definitions() {
        requirePlatform();
        List<JobDefinitionService.JobDefView> defs = safeListDefinitions();
        return Result.ok(defs, TraceContext.requestId(), TraceContext.traceId());
    }

    /** 任务定义详情。 */
    @GetMapping("/v1/admin/job/definition")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_DEFINITION_READ)
    public Result<JobDefinitionService.JobDefView> definition(@RequestParam("job_code") String jobCode) {
        requirePlatform();
        return Result.ok(definitionService.detail(jobCode), TraceContext.requestId(),
                TraceContext.traceId());
    }

    /** 新建任务定义：处置手册必填、资金类双人。 */
    @PostMapping("/v1/admin/job/definition/create")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_DEFINITION_CREATE)
    public Result<JobDefinitionService.JobDefView> createDefinition(
            @RequestBody JobDefinitionService.CreateCommand command) {
        TokenClaims claims = requirePlatform();
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        JobDefinitionService.CreateCommand withOperator = new JobDefinitionService.CreateCommand(
                command.jobCode(), command.jobName(), command.category(), command.financial(),
                command.dimension(), command.cronExpr(), command.timeoutSeconds(),
                command.retryTimes(), command.retryBackoffSeconds(), command.alarmGroup(),
                command.handbookUrl(), command.owner(), command.remark(),
                blankTo(claims.accountId(), command.submitter()), command.confirmer());
        return Result.ok(definitionService.create(withOperator), TraceContext.requestId(),
                TraceContext.traceId());
    }

    /** 编辑：只允许 cron/超时/重试/告警组/负责人；分片维度需发版。 */
    @PostMapping("/v1/admin/job/definition/edit")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_DEFINITION_EDIT)
    public Result<JobDefinitionService.JobDefView> editDefinition(
            @RequestBody JobDefinitionService.EditCommand command) {
        TokenClaims claims = requirePlatform();
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        JobDefinitionService.EditCommand withOperator = new JobDefinitionService.EditCommand(
                command.jobCode(), command.cronExpr(), command.timeoutSeconds(),
                command.retryTimes(), command.retryBackoffSeconds(), command.alarmGroup(),
                command.owner(), command.opNo(),
                blankTo(claims.accountId(), command.submitter()), command.confirmer());
        return Result.ok(definitionService.edit(withOperator), TraceContext.requestId(),
                TraceContext.traceId());
    }

    /** 停用（禁物理删除）；唯一承担职责的任务拒绝停用。 */
    @PostMapping("/v1/admin/job/definition/disable")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_DEFINITION_DISABLE)
    public Result<JobDefinitionService.JobDefView> disableDefinition(
            @RequestParam("job_code") String jobCode,
            @RequestParam(name = "reason", required = false) String reason) {
        TokenClaims claims = requirePlatform();
        return Result.ok(definitionService.disable(jobCode, reason, claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 启用：资金类双人。 */
    @PostMapping("/v1/admin/job/definition/enable")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_DEFINITION_ENABLE)
    public Result<JobDefinitionService.JobDefView> enableDefinition(
            @RequestParam("job_code") String jobCode,
            @RequestParam(name = "confirmer", required = false) String confirmer) {
        TokenClaims claims = requirePlatform();
        return Result.ok(definitionService.enable(jobCode, claims.accountId(), confirmer),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 复制：默认 DISABLED。 */
    @PostMapping("/v1/admin/job/definition/copy")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_DEFINITION_COPY)
    public Result<JobDefinitionService.JobDefView> copyDefinition(
            @RequestParam("source_job_code") String sourceJobCode,
            @RequestParam("new_job_code") String newJobCode,
            @RequestParam(name = "new_job_name", required = false) String newJobName) {
        TokenClaims claims = requirePlatform();
        return Result.ok(definitionService.copy(sourceJobCode, newJobCode, newJobName,
                        claims.accountId()), TraceContext.requestId(), TraceContext.traceId());
    }

    /** 表未初始化（如 CI 无库）时回落静态登记；不把"读不到库"变成 500。 */
    /** §15.4.2 任务定义导出：配置清单不含密钥（定义本身无密钥字段）。 */
    @GetMapping("/v1/admin/job/definitions/export")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_READ)
    public org.springframework.http.ResponseEntity<byte[]> exportDefinitions() {
        requirePlatform();
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("job_code,job_name,category,financial,dimension,cron,timeout_seconds,"
                + "retry_times,retry_backoff_seconds,alarm_group,handbook_url,owner,status\n");
        for (JobDefinitionService.JobDefView def : safeListDefinitions()) {
            csv.append(csv(def.jobCode())).append(',').append(csv(def.jobName())).append(',')
                    .append(csv(def.category())).append(',').append(def.financial()).append(',')
                    .append(csv(def.dimension())).append(',').append(csv(def.cronExpr())).append(',')
                    .append(def.timeoutSeconds()).append(',').append(def.retryTimes()).append(',')
                    .append(def.retryBackoffSeconds()).append(',').append(csv(def.alarmGroup()))
                    .append(',').append(csv(def.handbookUrl())).append(',')
                    .append(csv(def.owner())).append(',').append(csv(def.status())).append('\n');
        }
        return org.springframework.http.ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=job-definitions.csv")
                .contentType(new org.springframework.http.MediaType("text", "csv",
                        java.nio.charset.StandardCharsets.UTF_8))
                .body(csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** §15.4.2 导入预检：只算差异，不写库；缺处置手册单独列出。 */
    @PostMapping("/v1/admin/job/definition/import/preview")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_DEFINITION_WRITE)
    public Result<java.util.Map<String, Object>> previewImport(
            @RequestBody List<JobDefinitionService.JobDefView> incoming) {
        requirePlatform();
        if (incoming == null || incoming.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "导入清单为空");
        }
        java.util.Map<String, JobDefinitionService.JobDefView> existing = new java.util.LinkedHashMap<>();
        for (JobDefinitionService.JobDefView def : safeListDefinitions()) {
            existing.put(def.jobCode(), def);
        }
        List<String> created = new java.util.ArrayList<>();
        List<String> changed = new java.util.ArrayList<>();
        List<String> unchanged = new java.util.ArrayList<>();
        List<String> invalid = new java.util.ArrayList<>();
        for (JobDefinitionService.JobDefView def : incoming) {
            if (def == null || def.jobCode() == null || def.jobCode().isBlank()) {
                invalid.add("job_code 为空");
                continue;
            }
            if (def.handbookUrl() == null || def.handbookUrl().isBlank()) {
                invalid.add(def.jobCode() + "：无处置手册，不得保存");
                continue;
            }
            JobDefinitionService.JobDefView current = existing.get(def.jobCode());
            if (current == null) {
                created.add(def.jobCode());
            } else if (differs(current, def)) {
                changed.add(def.jobCode());
            } else {
                unchanged.add(def.jobCode());
            }
        }
        java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("create", created);
        result.put("update", changed);
        result.put("unchanged", unchanged);
        result.put("invalid", invalid);
        result.put("requires_confirm", true);
        return Result.ok(result, TraceContext.requestId(), TraceContext.traceId());
    }

    /** §15.4.2 导入确认：逐条新建/编辑；不做静默覆盖。 */
    @PostMapping("/v1/admin/job/definition/import/apply")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_DEFINITION_WRITE)
    public Result<java.util.Map<String, Object>> applyImport(
            @RequestBody List<JobDefinitionService.JobDefView> incoming) {
        TokenClaims claims = requirePlatform();
        if (incoming == null || incoming.isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "导入清单为空");
        }
        int created = 0;
        int updated = 0;
        List<String> failed = new java.util.ArrayList<>();
        for (JobDefinitionService.JobDefView def : incoming) {
            try {
                if (def == null || def.jobCode() == null || def.jobCode().isBlank()) {
                    failed.add("job_code 为空");
                    continue;
                }
                JobDefinitionService.JobDefView current;
                try {
                    current = definitionService.detail(def.jobCode());
                } catch (RuntimeException notFound) {
                    current = null;
                }
                if (current == null) {
                    definitionService.create(new JobDefinitionService.CreateCommand(
                            def.jobCode(), def.jobName(), def.category(), def.financial(),
                            def.dimension(), def.cronExpr(), def.timeoutSeconds(),
                            def.retryTimes(), def.retryBackoffSeconds(), def.alarmGroup(),
                            def.handbookUrl(), def.owner(), def.remark(), claims.accountId(),
                            null));
                    created++;
                } else if (differs(current, def)) {
                    definitionService.edit(new JobDefinitionService.EditCommand(
                            def.jobCode(), def.cronExpr(), def.timeoutSeconds(), def.retryTimes(),
                            def.retryBackoffSeconds(), def.alarmGroup(), def.owner(),
                            "IMPORT", claims.accountId(), null));
                    updated++;
                }
            } catch (RuntimeException e) {
                failed.add(def == null ? "null" : def.jobCode() + "：" + e.getMessage());
            }
        }
        java.util.Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("created", created);
        result.put("updated", updated);
        result.put("failed", failed);
        return Result.ok(result, TraceContext.requestId(), TraceContext.traceId());
    }

    private static boolean differs(JobDefinitionService.JobDefView current,
                                   JobDefinitionService.JobDefView incoming) {
        return !java.util.Objects.equals(current.cronExpr(), incoming.cronExpr())
                || current.timeoutSeconds() != incoming.timeoutSeconds()
                || current.retryTimes() != incoming.retryTimes()
                || current.retryBackoffSeconds() != incoming.retryBackoffSeconds()
                || !java.util.Objects.equals(current.alarmGroup(), incoming.alarmGroup())
                || !java.util.Objects.equals(current.owner(), incoming.owner());
    }

    private static String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private List<JobDefinitionService.JobDefView> safeListDefinitions() {
        try {
            List<JobDefinitionService.JobDefView> defs = definitionService.list();
            if (defs != null && !defs.isEmpty()) {
                return defs;
            }
        } catch (RuntimeException ignored) {
            // 库未就绪：回落静态登记（升级期双读，见 §15.4.2 迁移策略）
        }
        return JobRegistry.all().stream()
                .map(d -> new JobDefinitionService.JobDefView(d.code(), d.code(), d.category(),
                        d.financial(), d.dimension(), d.cron(), 600, 0, 60,
                        null, null, null, "ENABLED", null, null))
                .toList();
    }

    private static String blankTo(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    @PostMapping("/v1/admin/job/start")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_START)
    public Result<JobRecordVo> start(@RequestBody StartRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.jobCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // M07：资金类任务禁止手工 start（只能由调度/执行入口产生执行记录）
        if (JobRegistry.isFinancial(request.jobCode())) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "资金类任务禁止手工起止");
        }
        // V103（S09）：手工触发记 MANUAL + 操作人
        return Result.ok(JobRecordVo.of(jobService.start(request.jobCode(), claims.accountId(),
                        request.shardNo(), "MANUAL")),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/job/finish")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_FINISH)
    public Result<JobRecordVo> finish(@RequestBody FinishRequest request) {
        requirePlatform();
        if (request == null || request.jobNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // M07：资金类任务禁止手工 finish（防伪造 SUCCESS）；非资金类只能落 FAILED/ABORTED
        jobService.assertManualFinishAllowed(request.jobNo(), request.status());
        return Result.ok(JobRecordVo.of(jobService.finish(request.jobNo(), request.status(), request.total(),
                request.fail(), request.costMs())), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/job/rerun")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.JOB_RERUN)
    public Result<JobRecordVo> rerun(@RequestBody RerunRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(JobRecordVo.of(jobService.rerun(request.jobNo(), claims.accountId(),
                request.approver(), request.reason())), TraceContext.requestId(), TraceContext.traceId());
    }

    /** S09：执行记录分页查询（jobCode/status/trigger_type/时间范围可空）。 */
    @org.springframework.web.bind.annotation.GetMapping("/v1/admin/job/records")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.JOB_RECORD_READ)
    public Result<com.pay.milipay.common.api.PageResult<
            com.pay.milipay.govern.controller.dto.JobRecordVo>> records(
            @org.springframework.web.bind.annotation.RequestParam(value = "job_code", required = false)
            String jobCode,
            @org.springframework.web.bind.annotation.RequestParam(value = "status", required = false)
            String status,
            @org.springframework.web.bind.annotation.RequestParam(value = "trigger_type", required = false)
            String triggerType,
            @org.springframework.web.bind.annotation.RequestParam(value = "from", required = false)
            java.time.LocalDateTime from,
            @org.springframework.web.bind.annotation.RequestParam(value = "to", required = false)
            java.time.LocalDateTime to,
            @org.springframework.web.bind.annotation.RequestParam(value = "page", defaultValue = "1")
            int page,
            @org.springframework.web.bind.annotation.RequestParam(value = "page_size", defaultValue = "20")
            int pageSize) {
        requirePlatform();
        return Result.ok(jobService.records(jobCode, status, triggerType, from, to, page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
