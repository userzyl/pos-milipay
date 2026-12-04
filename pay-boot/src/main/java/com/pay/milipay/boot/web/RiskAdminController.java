package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.risk.entity.AmlReportPO;
import com.pay.milipay.risk.entity.DispositionRecordPO;
import com.pay.milipay.risk.entity.EvidencePackagePO;
import com.pay.milipay.risk.entity.JudicialAssistPO;
import com.pay.milipay.risk.entity.LegalHoldPO;
import com.pay.milipay.risk.entity.RiskInspectionPO;
import com.pay.milipay.risk.entity.RiskLevelPO;
import com.pay.milipay.risk.entity.RiskListPO;
import com.pay.milipay.risk.entity.RiskRulePO;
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

/**
 * 风控合规管理接口（平台域，P2-05）。
 *
 * <p>所有接口要求平台数据域；规则/名单/保全/取证/协查/处置均写审计所需的操作人与依据。
 * 未注册的权限码尚未接入 P2-14，本期按数据域 + 平台管理员边界控制。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.risk", name = "enabled", havingValue = "true")
public class RiskAdminController {

    public record DisableRequest(String ruleNo) {
    }

    public record RollbackRequest(String ruleNo, String targetVersion) {
    }

    public record RemoveListRequest(String listNo) {
    }

    public record ReleaseRequest(String holdNo, String approver) {
    }

    public record JudicialExecuteRequest(String assistNo, String executor1, String executor2,
                                         String result, String recordRef) {
    }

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
    public Result<List<RiskRulePO>> rules() {
        requirePlatform();
        return ok(ruleService.list());
    }

    @PostMapping("/v1/admin/risk/rule")
    public Result<RiskRulePO> publish(@RequestBody RiskRuleAdminService.RuleDraft draft) {
        requirePlatform();
        return ok(ruleService.publish(draft));
    }

    @PostMapping("/v1/admin/risk/rule/disable")
    public Result<Void> disable(@RequestBody DisableRequest request) {
        requirePlatform();
        if (request == null || request.ruleNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        ruleService.disable(request.ruleNo());
        return ok();
    }

    @PostMapping("/v1/admin/risk/rule/rollback")
    public Result<RiskRulePO> rollback(@RequestBody RollbackRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(ruleService.rollback(request.ruleNo(), request.targetVersion()));
    }

    // ---- 名单 ----

    @GetMapping("/v1/admin/risk/lists")
    public Result<List<RiskListPO>> lists(@RequestParam(name = "list_type", required = false) String listType,
                                          @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(listService.list(listType, tenantId));
    }

    @PostMapping("/v1/admin/risk/list")
    public Result<RiskListPO> addList(@RequestBody RiskListService.AddListCommand command) {
        requirePlatform();
        return ok(listService.add(command));
    }

    @PostMapping("/v1/admin/risk/list/remove")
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
    public Result<RiskApi.RiskDecision> evaluate(@RequestBody RiskApi.RiskRequest request) {
        requirePlatform();
        return ok(riskApi.evaluate(request));
    }

    // ---- 等级 ----

    @GetMapping("/v1/admin/risk/levels/{tenantId}/{mchNo}")
    public Result<RiskLevelService.LevelState> level(@PathVariable String tenantId,
                                                     @PathVariable String mchNo) {
        requirePlatform();
        return ok(levelService.current(tenantId, mchNo));
    }

    @GetMapping("/v1/admin/risk/levels/{tenantId}/{mchNo}/history")
    public Result<List<RiskLevelPO>> levelHistory(@PathVariable String tenantId,
                                                  @PathVariable String mchNo) {
        requirePlatform();
        return ok(levelService.history(tenantId, mchNo));
    }

    @PostMapping("/v1/admin/risk/level/change")
    public Result<RiskLevelService.LevelState> changeLevel(
            @RequestBody RiskLevelService.ChangeCommand command) {
        requirePlatform();
        return ok(levelService.change(command));
    }

    @PostMapping("/v1/admin/risk/level/assess")
    public Result<RiskLevelService.LevelState> assessLevel(
            @RequestBody RiskLevelService.AssessCommand command) {
        requirePlatform();
        return ok(levelService.assess(command));
    }

    // ---- 巡检 ----

    @GetMapping("/v1/admin/risk/inspections")
    public Result<List<RiskInspectionPO>> inspections(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "mch_no", required = false) String mchNo) {
        requirePlatform();
        return ok(inspectionService.list(tenantId, mchNo));
    }

    @PostMapping("/v1/admin/risk/inspection")
    public Result<RiskInspectionPO> inspect(
            @RequestBody RiskInspectionService.InspectCommand command) {
        requirePlatform();
        return ok(inspectionService.create(command));
    }

    // ---- AML ----

    @GetMapping("/v1/admin/risk/aml")
    public Result<List<AmlReportPO>> amlReports(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return ok(amlService.list(tenantId, status));
    }

    @PostMapping("/v1/admin/risk/aml/report")
    public Result<AmlReportService.SubmitResult> submitAml(
            @RequestBody AmlReportService.SubmitCommand command) {
        requirePlatform();
        return ok(amlService.submit(command));
    }

    // ---- 司法保全 ----

    @GetMapping("/v1/admin/risk/holds")
    public Result<List<LegalHoldPO>> holds(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return ok(holdService.list(tenantId, status));
    }

    @PostMapping("/v1/admin/risk/hold")
    public Result<LegalHoldPO> registerHold(
            @RequestBody LegalHoldService.RegisterCommand command) {
        requirePlatform();
        return ok(holdService.register(command));
    }

    @PostMapping("/v1/admin/risk/hold/release")
    public Result<LegalHoldPO> releaseHold(@RequestBody ReleaseRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(holdService.release(request.holdNo(), request.approver()));
    }

    @GetMapping("/v1/admin/risk/hold/check")
    public Result<Boolean> checkHold(@RequestParam String tenantId,
                                     @RequestParam String scopeType,
                                     @RequestParam String scopeRef) {
        requirePlatform();
        return ok(riskApi.underLegalHold(tenantId, scopeType, scopeRef));
    }

    // ---- 取证包 ----

    @GetMapping("/v1/admin/risk/evidences")
    public Result<List<EvidencePackagePO>> evidences(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "hold_no", required = false) String holdNo) {
        requirePlatform();
        return ok(evidenceService.list(tenantId, holdNo));
    }

    @PostMapping("/v1/admin/risk/evidence")
    public Result<EvidencePackagePO> generateEvidence(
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
        return ok(evidenceService.generate(secured));
    }

    // ---- 司法协查 ----

    @GetMapping("/v1/admin/risk/judicial")
    public Result<List<JudicialAssistPO>> judicial(
            @RequestParam(name = "hold_no", required = false) String holdNo) {
        requirePlatform();
        return ok(assistService.list(holdNo));
    }

    @PostMapping("/v1/admin/risk/judicial")
    public Result<JudicialAssistPO> registerJudicial(
            @RequestBody JudicialAssistService.RegisterCommand command) {
        requirePlatform();
        return ok(assistService.register(command));
    }

    @PostMapping("/v1/admin/risk/judicial/execute")
    public Result<JudicialAssistPO> executeJudicial(
            @RequestBody JudicialExecuteRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(assistService.execute(request.assistNo(),
                new JudicialAssistService.ExecuteCommand(request.executor1(), request.executor2(),
                        request.result(), request.recordRef())));
    }

    // ---- 处置记录 ----

    @GetMapping("/v1/admin/risk/dispositions")
    public Result<List<DispositionRecordPO>> dispositions(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "mch_no", required = false) String mchNo) {
        requirePlatform();
        return ok(dispositionService.list(tenantId, mchNo));
    }

    @PostMapping("/v1/admin/risk/disposition")
    public Result<DispositionRecordPO> dispose(
            @RequestBody DispositionService.CreateCommand command) {
        requirePlatform();
        return ok(dispositionService.create(command));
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
