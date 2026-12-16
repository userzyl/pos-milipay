package com.pay.milipay.govern.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.govern.service.AlertSilenceService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** §15.5 告警静默管理：时限、审批人、到期自动恢复。 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class AlertSilenceController {

    private final AlertSilenceService service;

    public AlertSilenceController(AlertSilenceService service) {
        this.service = service;
    }

    public record SilenceRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("rule_code") String ruleCode,
            @com.fasterxml.jackson.annotation.JsonProperty("reason") String reason,
            @com.fasterxml.jackson.annotation.JsonProperty("approver") String approver,
            @com.fasterxml.jackson.annotation.JsonProperty("start_at")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAt,
            @com.fasterxml.jackson.annotation.JsonProperty("end_at")
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endAt) {
    }

    public record RevokeRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("silence_no") String silenceNo) {
    }

    @PostMapping("/v1/admin/govern/alerts/silence")
    @RequirePermission(PermissionCodes.GOV_ALERT_WRITE)
    public Result<Map<String, Object>> create(@RequestBody SilenceRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.create(new AlertSilenceService.CreateCommand(request.ruleCode(),
                request.reason(), request.approver(), request.startAt(), request.endAt(),
                String.valueOf(claims.accountId()))));
    }

    @PostMapping("/v1/admin/govern/alerts/silence/revoke")
    @RequirePermission(PermissionCodes.GOV_ALERT_WRITE)
    public Result<Map<String, Object>> revoke(@RequestBody RevokeRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.revoke(request.silenceNo(), String.valueOf(claims.accountId())));
    }

    @GetMapping("/v1/admin/govern/alerts/silence")
    @RequirePermission(PermissionCodes.GOV_ALERT_READ)
    public Result<List<Map<String, Object>>> list(
            @RequestParam(name = "rule_code", required = false) String ruleCode,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        requirePlatform();
        return ok(service.list(ruleCode, status, page, size));
    }

    private static TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    private static <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
}
