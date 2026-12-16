package com.pay.milipay.merchant.controller.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.service.RateAdminService;
import com.pay.milipay.merchant.service.RateAdminService.ProfitRuleView;
import com.pay.milipay.merchant.service.RateAdminService.RateView;
import com.pay.milipay.merchant.service.RateAdminService.TrialResult;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 费率与分润配置管理端（§5.7 / AUD-14 / B-06）。
 *
 * <p>五步顺序在服务层实现，本控制器只做域校验与参数校验。
 * 成本构成（costBp / spProfitBp / platformRetainBp）只出现在<b>入参</b>，
 * <b>不出现在任何响应</b>——服务商与商户看不到成本（§5.7.1）。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class RateAdminController {

    private final RateAdminService service;

    public RateAdminController(RateAdminService service) {
        this.service = service;
    }

    public record TrialRequest(@JsonProperty("tenant_id") String tenantId,
                               @JsonProperty("mch_no") String mchNo,
                               @JsonProperty("target_rate_bp") Integer targetRateBp,
                               @JsonProperty("cost_bp") Integer costBp,
                               @JsonProperty("sp_profit_bp") Integer spProfitBp,
                               @JsonProperty("platform_retain_bp") Integer platformRetainBp,
                               @JsonProperty("contract_cap_bp") Integer contractCapBp) {
    }

    public record SaveRequest(@JsonProperty("tenant_id") String tenantId,
                              @JsonProperty("mch_no") String mchNo,
                              @JsonProperty("rate_bp") Integer rateBp,
                              @JsonProperty("fixed_fee") Long fixedFee,
                              @JsonProperty("cap_fee") Long capFee,
                              @JsonProperty("effective_from") LocalDateTime effectiveFrom,
                              @JsonProperty("confirm_doc_ref") String confirmDocRef,
                              @JsonProperty("approved_by") String approvedBy,
                              // ---- §5.7 前端新 payload（apps/op/src/api/rate.ts） ----
                              @JsonProperty("scope") String scope,
                              @JsonProperty("target_type") String targetType,
                              @JsonProperty("target_no") String targetNo,
                              @JsonProperty("target_rate_bp") Integer targetRateBp,
                              @JsonProperty("dimension") String dimension,
                              @JsonProperty("dimension_value") String dimensionValue,
                              @JsonProperty("basis_no") String basisNo,
                              @JsonProperty("effective_time") String effectiveTime,
                              @JsonProperty("urgent") Boolean urgent,
                              @JsonProperty("urgent_reason") String urgentReason,
                              @JsonProperty("confirm_by") String confirmBy,
                              @JsonProperty("second_confirm_by") String secondConfirmBy,
                              @JsonProperty("sp_no") String spNo,
                              @JsonProperty("rules") List<AgentRuleRequest> rules) {
    }

    public record AgentRuleRequest(@JsonProperty("agent_no") String agentNo,
                                   @JsonProperty("profit_bp") Integer profitBp) {
    }

    public record EffectRequest(@JsonProperty("tenant_id") String tenantId,
                                @JsonProperty("mch_no") String mchNo,
                                @JsonProperty("version_no") String versionNo,
                                @JsonProperty("effect_at") LocalDateTime effectAt) {
    }
    public record ApproveRequest(@JsonProperty("tenant_id") String tenantId,
                                 @JsonProperty("mch_no") String mchNo,
                                 @JsonProperty("version_no") String versionNo,
                                 @JsonProperty("approver") String approver) {
    }

    public record RollbackRequest(@JsonProperty("tenant_id") String tenantId,
                                  @JsonProperty("mch_no") String mchNo,
                                  @JsonProperty("target_version_no") String targetVersionNo,
                                  @JsonProperty("version_no") String versionNo,
                                  @JsonProperty("reason") String reason) {
    }

    public record RejectRequest(@JsonProperty("version_no") String versionNo,
                                @JsonProperty("reason") String reason) {
    }

    public record BatchRequest(@JsonProperty("items") List<SaveRequest> items,
                               @JsonProperty("batch_reason") String batchReason,
                               @JsonProperty("op_no") String opNo,
                               @JsonProperty("scope") String scope,
                               @JsonProperty("scope_value") String scopeValue,
                               @JsonProperty("target_rate_bp") Integer targetRateBp,
                               @JsonProperty("basis_no") String basisNo) {
    }

    public record SelfAdjustRequest(@JsonProperty("mch_tenant_id") String mchTenantId,
                                    @JsonProperty("mch_no") String mchNo,
                                    @JsonProperty("rate_bp") Integer rateBp) {
    }

    public record ProfitRuleRequest(@JsonProperty("sp_no") String spNo,
                                    @JsonProperty("level") Integer level,
                                    @JsonProperty("base_type") String baseType,
                                    @JsonProperty("rate_bp") Integer rateBp,
                                    @JsonProperty("cap_bp") Integer capBp,
                                    @JsonProperty("effective_from") LocalDateTime effectiveFrom) {
    }
    /**
     * 四类配置对象共用一个列表接口，靠 {@code scope} 区分（§5.7.1）。
     *
     * <p>不传 scope 时保持旧契约（按 tenant_id [+ mch_no] 返回 RateView 列表）；
     * 传 scope 时按前端 apps/op/src/api/rate.ts 的结构返回。成本构成只出现在
     * 平台视角的商户费率行，且仅平台域可读。</p>
     */
    @GetMapping("/v1/admin/rate/list")
    @RequirePermission(PermissionCodes.RATE_READ)
    public Result<?> list(@RequestParam(name = "tenant_id", required = false) String tenantId,
                          @RequestParam(name = "mch_no", required = false) String mchNo,
                          @RequestParam(name = "scope", required = false) String scope,
                          @RequestParam(name = "keyword", required = false) String keyword,
                          @RequestParam(name = "sp_no", required = false) String spNo,
                          @RequestParam(name = "status", required = false) String status,
                          @RequestParam(name = "target_type", required = false) String targetType) {
        requirePlatform();
        if (scope == null || scope.isBlank()) {
            if (tenantId == null || tenantId.isBlank()) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "tenant_id 或 scope 必填");
            }
            return Result.ok(service.listRates(tenantId, mchNo), TraceContext.requestId(),
                    TraceContext.traceId());
        }
        Object data = switch (scope.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "MERCHANT" -> service.listMerchantRateItems(keyword, spNo);
            case "SP_PROFIT" -> service.listSpProfitItems(keyword);
            case "AGENT_PROFIT" -> service.listAgentProfitItems(spNo);
            case "VERSION" -> service.listVersionItems(status, keyword, targetType);
            default -> throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "scope 只能是 MERCHANT / SP_PROFIT / AGENT_PROFIT / VERSION: " + scope);
        };
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
    @GetMapping("/v1/admin/rate/detail")
    @RequirePermission(PermissionCodes.RATE_DETAIL)
    public Result<RateView> detail(@RequestParam("tenant_id") String tenantId,
                                   @RequestParam("mch_no") String mchNo,
                                   @RequestParam("version_no") String versionNo) {
        requirePlatform();
        return Result.ok(service.detail(tenantId, mchNo, versionNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 第 1 步：试算不落库。 */
    @PostMapping("/v1/admin/rate/trial")
    @RequirePermission(PermissionCodes.RATE_TRIAL)
    public Result<TrialResult> trial(@RequestBody TrialRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.targetRateBp() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.trial(new RateAdminService.TrialCommand(request.tenantId(),
                        request.mchNo(), request.targetRateBp(),
                        request.costBp() == null ? 0 : request.costBp(),
                        request.spProfitBp() == null ? 0 : request.spProfitBp(),
                        request.platformRetainBp() == null ? 0 : request.platformRetainBp(),
                        request.contractCapBp())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 第 2 步：保存生成 DRAFT；兼容旧 payload 与前端新 payload（scope/target_type）。 */
    @PostMapping("/v1/admin/rate/save")
    @RequirePermission(PermissionCodes.RATE_SAVE)
    public Result<?> save(@RequestBody SaveRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if ("AGENT_PROFIT".equalsIgnoreCase(request.scope())) {
            if (request.rules() == null) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "代理分润规则 rules 必填");
            }
            List<RateAdminService.AgentProfitInput> rules = request.rules().stream()
                    .filter(java.util.Objects::nonNull)
                    .map(rule -> new RateAdminService.AgentProfitInput(rule.agentNo(),
                            rule.profitBp() == null ? 0 : rule.profitBp()))
                    .toList();
            return Result.ok(service.saveAgentProfitChain(
                            new RateAdminService.AgentProfitSaveCommand(request.spNo(), rules,
                                    claims.accountId())),
                    TraceContext.requestId(), TraceContext.traceId());
        }
        if (request.targetType() != null && !request.targetType().isBlank()) {
            if (request.targetNo() == null || request.targetRateBp() == null) {
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "target_no 与 target_rate_bp 必填");
            }
            return Result.ok(service.saveContract(new RateAdminService.ContractSaveCommand(
                            request.targetType(), request.targetNo(), request.targetRateBp(),
                            request.dimension(), request.dimensionValue(), request.basisNo(),
                            request.effectiveTime(), Boolean.TRUE.equals(request.urgent()),
                            request.urgentReason(), request.confirmBy(),
                            request.secondConfirmBy(), claims.accountId())),
                    TraceContext.requestId(), TraceContext.traceId());
        }
        return Result.ok(service.save(toSaveCommand(request, claims)), TraceContext.requestId(),
                TraceContext.traceId());
    }
    @PostMapping("/v1/admin/rate/approve")
    @RequirePermission(PermissionCodes.RATE_APPROVE_STEP)
    public Result<RateView> approve(@RequestBody ApproveRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.mchNo() == null
                || request.versionNo() == null || request.approver() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.approve(request.tenantId(), request.mchNo(),
                        request.versionNo(), request.approver()),
                TraceContext.requestId(), TraceContext.traceId());
    }
    @PostMapping("/v1/admin/rate/effect")
    @RequirePermission(PermissionCodes.RATE_EFFECT)
    public Result<?> effect(@RequestBody EffectRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.versionNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // 新契约只传 version_no：服务端按版本查对象（对象归属不信任请求体）。
        if (request.tenantId() == null || request.tenantId().isBlank()
                || request.mchNo() == null || request.mchNo().isBlank()) {
            return Result.ok(service.effectByVersionNo(request.versionNo(), claims.accountId()),
                    TraceContext.requestId(), TraceContext.traceId());
        }
        return Result.ok(service.effect(request.tenantId(), request.mchNo(),
                        request.versionNo(), request.effectAt()),
                TraceContext.requestId(), TraceContext.traceId());
    }
    @PostMapping("/v1/admin/rate/rollback")
    @RequirePermission(PermissionCodes.RATE_ROLLBACK)
    public Result<?> rollback(@RequestBody RollbackRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || (request.versionNo() == null && request.targetVersionNo() == null)) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "version_no 必填");
        }
        if (request.versionNo() != null && (request.tenantId() == null
                || request.tenantId().isBlank() || request.mchNo() == null
                || request.mchNo().isBlank())) {
            return Result.ok(service.rollbackByVersionNo(request.versionNo(), request.reason(),
                            claims.accountId()),
                    TraceContext.requestId(), TraceContext.traceId());
        }
        if (request.tenantId() == null || request.mchNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String target = request.targetVersionNo() == null
                ? request.versionNo() : request.targetVersionNo();
        return Result.ok(service.rollback(request.tenantId(), request.mchNo(), target,
                        claims.accountId(), request.reason()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** §5.7.2 状态机补齐：审批中 → 已驳回（理由必填）。 */
    @PostMapping("/v1/admin/rate/reject")
    @RequirePermission(PermissionCodes.RATE_APPROVE_STEP)
    public Result<RateView> reject(@RequestBody RejectRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.versionNo() == null || request.reason() == null
                || request.reason().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "version_no 与驳回理由必填");
        }
        return Result.ok(service.reject(request.versionNo(), request.reason(),
                        claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }
    @PostMapping("/v1/admin/rate/batch")
    @RequirePermission(PermissionCodes.RATE_BATCH)
    public Result<?> batch(@RequestBody BatchRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // 新契约：按筛选集（某服务商全部 / 某类目全部）批量，任一失败整单拒绝。
        if (request.scope() != null && !request.scope().isBlank()) {
            if (request.scopeValue() == null || request.targetRateBp() == null) {
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "scope_value 与 target_rate_bp 必填");
            }
            return Result.ok(service.batchByScope(request.scope(), request.scopeValue(),
                            request.targetRateBp(), request.basisNo(), claims.accountId()),
                    TraceContext.requestId(), TraceContext.traceId());
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        List<RateAdminService.SaveCommand> commands = request.items().stream()
                .map(item -> toSaveCommand(item, claims)).toList();
        return Result.ok(service.batch(new RateAdminService.BatchCommand(commands,
                        request.batchReason(), request.opNo())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 服务商自助调价：区间与步长校验，越界直接拒绝。 */
    @PostMapping("/v1/partner/rate/self-adjust")
    @RequirePermission(PermissionCodes.RATE_SELF_ADJUST)
    public Result<RateView> selfAdjust(@RequestBody SelfAdjustRequest request) {
        TokenClaims claims = requireServiceProvider();
        if (request == null || request.mchTenantId() == null || request.mchNo() == null
                || request.rateBp() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.selfAdjust(claims.tenantId(), request.mchTenantId(),
                        request.mchNo(), request.rateBp(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    // ===== 分润规则 =====
    @GetMapping("/v1/admin/profit/rules")
    @RequirePermission(PermissionCodes.PROFIT_RULE_READ)
    public Result<List<ProfitRuleView>> profitRules(@RequestParam("sp_tenant_id") String spTenantId,
                                                     @RequestParam(name = "sp_no", required = false) String spNo) {
        requirePlatform();
        return Result.ok(service.listProfitRules(spTenantId, spNo),
                TraceContext.requestId(), TraceContext.traceId());
    }
    @PostMapping("/v1/admin/profit/rules")
    @RequirePermission(PermissionCodes.PROFIT_RULE_WRITE)
    public Result<ProfitRuleView> saveProfitRule(@RequestParam("sp_tenant_id") String spTenantId,
                                                 @RequestBody ProfitRuleRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.spNo() == null || request.level() == null
                || request.rateBp() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.saveProfitRule(spTenantId, request.spNo(), request.level(),
                        request.baseType(), request.rateBp(), request.capBp(),
                        request.effectiveFrom(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private RateAdminService.SaveCommand toSaveCommand(SaveRequest request, TokenClaims claims) {
        if (request == null || request.tenantId() == null || request.mchNo() == null
                || request.rateBp() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return new RateAdminService.SaveCommand(request.tenantId(), request.mchNo(),
                request.rateBp(), request.fixedFee() == null ? 0L : request.fixedFee(),
                request.capFee(), request.effectiveFrom(), request.confirmDocRef(),
                request.approvedBy(), claims.accountId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    private TokenClaims requireServiceProvider() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.SERVICE_PROVIDER) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
