package com.pay.milipay.risk.controller.admin;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.risk.controller.dto.RiskRuleVo;
import com.pay.milipay.risk.controller.dto.RiskListVo;
import com.pay.milipay.risk.controller.dto.RiskLevelVo;
import com.pay.milipay.risk.controller.dto.RiskInspectionVo;
import com.pay.milipay.risk.controller.dto.AmlReportVo;
import com.pay.milipay.risk.controller.dto.LegalHoldVo;
import com.pay.milipay.risk.controller.dto.EvidencePackageVo;
import com.pay.milipay.risk.controller.dto.JudicialAssistVo;
import com.pay.milipay.risk.controller.dto.DispositionRecordVo;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.risk.service.AmlReportService;
import com.pay.milipay.risk.service.DispositionService;
import com.pay.milipay.risk.service.EvidencePackageService;
import com.pay.milipay.risk.service.JudicialAssistService;
import com.pay.milipay.risk.service.LegalHoldService;
import com.pay.milipay.risk.service.RiskInspectionService;
import com.pay.milipay.risk.service.RiskLevelService;
import com.pay.milipay.risk.service.RiskListService;
import com.pay.milipay.risk.service.RiskRuleAdminService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.pay.milipay.risk.controller.dto.*;

/**
 * 风控合规管理接口（平台域，P2-05）。
 *
 * <p>所有接口要求平台数据域；规则/名单/保全/取证/协查/处置均写审计所需的操作人与依据。
 * 未注册的权限码尚未接入 P2-14，本期按数据域 + 平台管理员边界控制。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskAdminController {

    private final RiskRuleAdminService ruleService;
    private final RiskListService listService;
    private final RiskApi riskApi;
    private final RiskLevelService levelService;
    private final RiskInspectionService inspectionService;
    private final AmlReportService amlService;
    private final LegalHoldService holdService;
    private final EvidencePackageService evidenceService;
    private final JudicialAssistService assistService;
    private final DispositionService dispositionService;

    public RiskAdminController(RiskRuleAdminService ruleService, RiskListService listService,
                               RiskApi riskApi, RiskLevelService levelService,
                               RiskInspectionService inspectionService, AmlReportService amlService,
                               LegalHoldService holdService, EvidencePackageService evidenceService,
                               JudicialAssistService assistService,
                               DispositionService dispositionService) {
        this.ruleService = ruleService;
        this.listService = listService;
        this.riskApi = riskApi;
        this.levelService = levelService;
        this.inspectionService = inspectionService;
        this.amlService = amlService;
        this.holdService = holdService;
        this.evidenceService = evidenceService;
        this.assistService = assistService;
        this.dispositionService = dispositionService;
    }

    // ---- 规则 ----

    @GetMapping("/v1/admin/risk/rules")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_RULE_READ)
    public Result<List<RiskRuleVo>> rules() {
        requirePlatform();
        return ok(RiskRuleVo.ofList(ruleService.list()));
    }

    @GetMapping("/v1/admin/risk/rules/detail")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_RULE_DETAIL)
    public Result<RiskRuleVo> ruleDetail(@RequestParam("rule_no") String ruleNo) {
        requirePlatform();
        return ok(RiskRuleVo.of(ruleService.detail(ruleNo)));
    }

    @GetMapping("/v1/admin/risk/rules/options")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_RULE_OPTIONS)
    public Result<java.util.List<RuleOption>> ruleOptions() {
        requirePlatform();
        return ok(ruleService.ruleOptions().stream()
                .map(r -> new RuleOption(r.ruleNo(), r.ruleType(), r.status(), r.ruleVersion())).toList());
    }

    @PostMapping("/v1/admin/risk/rule")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.RISK_RULE_UPDATE)
    public Result<RiskRuleVo> publish(@RequestBody RiskRuleAdminService.RuleDraft draft) {
        requirePlatform();
        return ok(RiskRuleVo.of(ruleService.publish(draft)));
    }

    @PostMapping("/v1/admin/risk/rule/disable")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_RULE_DISABLE)
    public Result<Void> disable(@RequestBody DisableRequest request) {
        requirePlatform();
        if (request == null || request.ruleNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ruleService.disable(request.ruleNo());
        return ok();
    }

    @PostMapping("/v1/admin/risk/rule/rollback")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_RULE_ROLLBACK)
    public Result<RiskRuleVo> rollback(@RequestBody RollbackRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(RiskRuleVo.of(ruleService.rollback(request.ruleNo(), request.targetVersion())));
    }

    // ---- 名单 ----

    @GetMapping("/v1/admin/risk/lists")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_LIST_READ)
    public Result<List<RiskListVo>> lists(@RequestParam(name = "list_type", required = false) String listType,
                                          @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(RiskListVo.ofList(listService.list(listType, tenantId)));
    }

    @PostMapping("/v1/admin/risk/list")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_LIST_WRITE)
    public Result<RiskListVo> addList(@RequestBody RiskListService.AddListCommand command) {
        requirePlatform();
        return ok(RiskListVo.of(listService.add(command)));
    }

    @PostMapping("/v1/admin/risk/list/remove")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_LIST_REMOVE)
    public Result<Void> removeList(@RequestBody RemoveListRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        listService.remove(request.listNo());
        return ok();
    }

    // ---- 同步判定 ----

    @PostMapping("/v1/admin/risk/evaluate")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_EVALUATE)
    public Result<RiskApi.RiskDecision> evaluate(@RequestBody RiskApi.RiskRequest request) {
        requirePlatform();
        return ok(riskApi.evaluate(request));
    }

    // ---- 等级 ----

    @GetMapping("/v1/admin/risk/levels/{tenantId}/{mchNo}")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_LEVEL_READ)
    public Result<RiskLevelService.LevelState> level(@PathVariable String tenantId,
                                                     @PathVariable String mchNo) {
        requirePlatform();
        return ok(levelService.current(tenantId, mchNo));
    }

    @GetMapping("/v1/admin/risk/levels/{tenantId}/{mchNo}/history")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_LEVEL_HISTORY)
    public Result<List<RiskLevelVo>> levelHistory(@PathVariable String tenantId,
                                                  @PathVariable String mchNo) {
        requirePlatform();
        return ok(RiskLevelVo.ofList(levelService.history(tenantId, mchNo)));
    }

    @PostMapping("/v1/admin/risk/level/change")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_LEVEL_WRITE)
    public Result<RiskLevelService.LevelState> changeLevel(
            @RequestBody RiskLevelService.ChangeCommand command) {
        requirePlatform();
        return ok(levelService.change(command));
    }

    @PostMapping("/v1/admin/risk/level/assess")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_LEVEL_ASSESS)
    public Result<RiskLevelService.LevelState> assessLevel(
            @RequestBody RiskLevelService.AssessCommand command) {
        requirePlatform();
        return ok(levelService.assess(command));
    }

    // ---- 巡检 ----

    @GetMapping("/v1/admin/risk/inspections")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_INSPECTION_READ)
    public Result<List<RiskInspectionVo>> inspections(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "mch_no", required = false) String mchNo) {
        requirePlatform();
        return ok(RiskInspectionVo.ofList(inspectionService.list(tenantId, mchNo)));
    }

    @PostMapping("/v1/admin/risk/inspection")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_INSPECTION_WRITE)
    public Result<RiskInspectionVo> inspect(
            @RequestBody RiskInspectionService.InspectCommand command) {
        requirePlatform();
        return ok(RiskInspectionVo.of(inspectionService.create(command)));
    }

    // ---- AML ----

    @GetMapping("/v1/admin/risk/aml")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_AML_READ)
    public Result<List<AmlReportVo>> amlReports(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return ok(AmlReportVo.ofList(amlService.list(tenantId, status)));
    }

    @PostMapping("/v1/admin/risk/aml/report")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_AML_WRITE)
    public Result<AmlReportService.SubmitResult> submitAml(
            @RequestBody AmlReportService.SubmitCommand command) {
        requirePlatform();
        return ok(amlService.submit(command));
    }

    // ---- 司法保全 ----

    @GetMapping("/v1/admin/risk/holds")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_HOLD_READ)
    public Result<List<LegalHoldVo>> holds(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return ok(LegalHoldVo.ofList(holdService.list(tenantId, status)));
    }

    @PostMapping("/v1/admin/risk/hold")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_HOLD_WRITE)
    public Result<LegalHoldVo> registerHold(
            @RequestBody LegalHoldService.RegisterCommand command) {
        requirePlatform();
        return ok(LegalHoldVo.of(holdService.register(command)));
    }

    @PostMapping("/v1/admin/risk/hold/release")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_HOLD_RELEASE)
    public Result<LegalHoldVo> releaseHold(@RequestBody ReleaseRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(LegalHoldVo.of(holdService.release(request.holdNo(), request.approver())));
    }

    @GetMapping("/v1/admin/risk/hold/check")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_HOLD_CHECK)
    public Result<Boolean> checkHold(@RequestParam String tenantId,
                                     @RequestParam String scopeType,
                                     @RequestParam String scopeRef) {
        requirePlatform();
        return ok(riskApi.underLegalHold(tenantId, scopeType, scopeRef));
    }

    // ---- 取证包 ----

    @GetMapping("/v1/admin/risk/evidences")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_EVIDENCE_READ)
    public Result<List<EvidencePackageVo>> evidences(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "hold_no", required = false) String holdNo) {
        requirePlatform();
        return ok(EvidencePackageVo.ofList(evidenceService.list(tenantId, holdNo)));
    }

    @PostMapping("/v1/admin/risk/evidence")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_EVIDENCE_WRITE)
    public Result<EvidencePackageVo> generateEvidence(
            @RequestBody EvidencePackageService.GenerateCommand command) {
        TokenClaims claims = requirePlatform();
        if (command == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // 岗位取自服务端会话，不信任请求体；生成人同样取当前账号
        EvidencePackageService.GenerateCommand secured = new EvidencePackageService.GenerateCommand(
                command.tenantId(), command.holdNo(), command.scope(), command.rowCnt(),
                command.fileRef(), command.fileHash(), claims.accountId(), command.approvedBy(),
                command.purpose(), claims.roles());
        return ok(EvidencePackageVo.of(evidenceService.generate(secured)));
    }

    // ---- 司法协查 ----

    @GetMapping("/v1/admin/risk/judicial")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_JUDICIAL_READ)
    public Result<List<JudicialAssistVo>> judicial(
            @RequestParam(name = "hold_no", required = false) String holdNo) {
        requirePlatform();
        return ok(JudicialAssistVo.ofList(assistService.list(holdNo)));
    }

    @PostMapping("/v1/admin/risk/judicial")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_JUDICIAL_WRITE)
    public Result<JudicialAssistVo> registerJudicial(
            @RequestBody JudicialAssistService.RegisterCommand command) {
        requirePlatform();
        return ok(JudicialAssistVo.of(assistService.register(command)));
    }

    @PostMapping("/v1/admin/risk/judicial/execute")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_JUDICIAL_EXECUTE)
    public Result<JudicialAssistVo> executeJudicial(
            @RequestBody JudicialExecuteRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(JudicialAssistVo.of(assistService.execute(request.assistNo(),
                new JudicialAssistService.ExecuteCommand(request.executor1(), request.executor2(),
                        request.result(), request.recordRef()))));
    }

    // ---- 处置记录 ----

    @GetMapping("/v1/admin/risk/dispositions")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_DISPOSITION_READ)
    public Result<List<DispositionRecordVo>> dispositions(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "mch_no", required = false) String mchNo) {
        requirePlatform();
        return ok(DispositionRecordVo.ofList(dispositionService.list(tenantId, mchNo)));
    }

    @PostMapping("/v1/admin/risk/disposition")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.RISK_DISPOSITION_WRITE)
    public Result<DispositionRecordVo> dispose(
            @RequestBody DispositionService.CreateCommand command) {
        requirePlatform();
        return ok(DispositionRecordVo.of(dispositionService.create(command)));
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    private <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }

    private Result<Void> ok() {
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }
}
