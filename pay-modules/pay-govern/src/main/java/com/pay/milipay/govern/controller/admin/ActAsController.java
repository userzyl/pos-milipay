package com.pay.milipay.govern.controller.admin;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.govern.service.ActAsService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.time.LocalDateTime;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * §15.2 代操作申请 / 双人复核 / 列表。
 *
 * <p>进入实际只读浏览仍走 {@code /v1/admin/view-as}（密码 + 审批单号校验），
 * 本控制器负责审批链与台账，避免把"审批"和"切换浏览态"混在一个接口里。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class ActAsController {

    private final ActAsService service;

    public ActAsController(ActAsService service) {
        this.service = service;
    }

    public record ApplyRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("target_tenant_id") String targetTenantId,
            @com.fasterxml.jackson.annotation.JsonProperty("reason") String reason,
            @com.fasterxml.jackson.annotation.JsonProperty("scope_json") String scopeJson,
            @com.fasterxml.jackson.annotation.JsonProperty("start_at")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAt,
            @com.fasterxml.jackson.annotation.JsonProperty("expire_at")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime expireAt) {
    }

    public record DecideRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("request_no") String requestNo,
            @com.fasterxml.jackson.annotation.JsonProperty("decision") String decision) {
    }

    @PostMapping("/v1/admin/act-as/apply")
    @RequirePermission(PermissionCodes.GOV_ACTAS_APPLY)
    public Result<Map<String, Object>> apply(@RequestBody ApplyRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.apply(new ActAsService.ApplyCommand(operator(claims), claims.tenantId(),
                request.targetTenantId(), request.reason(), request.scopeJson(),
                request.startAt(), request.expireAt())));
    }

    @PostMapping("/v1/admin/act-as/decide")
    @RequirePermission(PermissionCodes.GOV_ACTAS_APPROVE)
    public Result<Map<String, Object>> decide(@RequestBody DecideRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.requestNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String approver = operator(claims);
        if ("REJECT".equalsIgnoreCase(request.decision())) {
            return ok(service.reject(request.requestNo(), approver));
        }
        return ok(service.approve(request.requestNo(), approver));
    }

    @GetMapping("/v1/admin/act-as")
    @RequirePermission(PermissionCodes.GOV_ACTAS_APPLY)
    public Result<PageResult<Map<String, Object>>> list(
            @RequestParam(name = "applicant_id", required = false) String applicantId,
            @RequestParam(name = "target_tenant_id", required = false) String targetTenantId,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        requirePlatform();
        ActAsService.Page result = service.list(applicantId, targetTenantId, status, page, size);
        return ok(new PageResult<>(result.list(), result.total(), result.hasMore()));
    }

    private static TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    private static String operator(TokenClaims claims) {
        return claims == null ? "system" : String.valueOf(claims.accountId());
    }

    private static <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
}
