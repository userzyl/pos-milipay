package com.pay.milipay.identity.controller.admin;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.identity.service.IdentityAdminService;
import com.pay.milipay.isolation.context.DataScope;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台治理：账号目录与批量动作（P-OP-11 / §3.11.3 / §3.12）。
 *
 * <p>账号列表按 §3.11.3 补齐列与筛选；无权限返回 403（由 requirePlatform + 权限码拦截），
 * 不返回空列表（§3.12.1 空态口径）。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class IdentityAdminController {

    private final IdentityAdminService service;

    /** 安全事件日志契约；未装配（单测）时跳过。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    public IdentityAdminController(IdentityAdminService service) {
        this.service = service;
    }

    public record BatchDisableRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_id") String tenantId,
            @com.fasterxml.jackson.annotation.JsonProperty("account_nos") List<String> accountNos,
            @com.fasterxml.jackson.annotation.JsonProperty("user_nos") List<String> userNos,
            @com.fasterxml.jackson.annotation.JsonProperty("reason") String reason) {
    }

    public record BatchRoleRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_id") String tenantId,
            @com.fasterxml.jackson.annotation.JsonProperty("account_nos") List<String> accountNos,
            @com.fasterxml.jackson.annotation.JsonProperty("user_nos") List<String> userNos,
            @com.fasterxml.jackson.annotation.JsonProperty("role_code") String roleCode) {
    }

    /**
     * 账号目录：搜索（登录名/姓名/手机号后四位）+ 筛选 + 排序 + 分页/游标。
     *
     * @param entry 入口（平台/服务商/商户/直连），映射到 owner_type
     * @param sort  白名单 created_at / recent_login_at / status；非白名单忽略
     */
    @GetMapping("/v1/admin/govern/accounts")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.GOV_ACCOUNT_READ)
    public Result<PageResult<Map<String, Object>>> accounts(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "owner_type", required = false) String ownerType,
            @RequestParam(name = "data_scope", required = false) String dataScope,
            @RequestParam(name = "entry", required = false) String entry,
            @RequestParam(name = "role_code", required = false) String roleCode,
            @RequestParam(name = "created_from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime createdFrom,
            @RequestParam(name = "created_to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime createdTo,
            @RequestParam(name = "last_login_from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime lastLoginFrom,
            @RequestParam(name = "last_login_to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime lastLoginTo,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "order", required = false) String order,
            @RequestParam(name = "cursor", required = false) String cursor,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        String effectiveOwnerType = firstNonBlank(ownerType, dataScope, ownerTypeOfEntry(entry));
        return Result.ok(service.search(new IdentityAdminService.AccountQuery(
                        tenantId, keyword, status, effectiveOwnerType, roleCode, createdFrom,
                        createdTo, lastLoginFrom, lastLoginTo, sort, order, page, pageSize, cursor)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/govern/accounts/batch-disable")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.GOV_ACCOUNT_DISABLE)
    public Result<Map<String, Object>> batchDisable(@RequestBody BatchDisableRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        List<String> accounts = request.accountNos() == null || request.accountNos().isEmpty()
                ? request.userNos() : request.accountNos();
        return Result.ok(service.batchDisable(request.tenantId(), accounts, request.reason(),
                        operator()), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/govern/accounts/batch-roles")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.GOV_ACCOUNT_EDIT)
    public Result<Map<String, Object>> batchRoles(@RequestBody BatchRoleRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        List<String> accounts = request.accountNos() == null || request.accountNos().isEmpty()
                ? request.userNos() : request.accountNos();
        return Result.ok(service.batchChangeRoles(request.tenantId(), accounts,
                        request.roleCode(), operator()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 批量导出：≤5000 行同步 CSV（UTF-8 BOM）；导出行为写导出审计（§3.12.3）。 */
    @GetMapping("/v1/admin/govern/accounts/export")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.GOV_ACCOUNT_READ)
    public ResponseEntity<byte[]> export(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "owner_type", required = false) String ownerType,
            @RequestParam(name = "role_code", required = false) String roleCode,
            @RequestParam(name = "created_from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime createdFrom,
            @RequestParam(name = "created_to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime createdTo,
            @RequestParam(name = "last_login_from", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime lastLoginFrom,
            @RequestParam(name = "last_login_to", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime lastLoginTo,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "order", required = false) String order,
            HttpServletRequest httpRequest) {
        requirePlatform();
        byte[] csv = service.exportCsv(new IdentityAdminService.AccountQuery(tenantId, keyword,
                        status, ownerType, roleCode, createdFrom, createdTo, lastLoginFrom,
                        lastLoginTo, sort, order, 1, EXPORT_LIMIT,
                        null),
                operator(), clientIp(httpRequest));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=accounts-" + System.currentTimeMillis() + ".csv")
                .contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                .body(csv);
    }

    @GetMapping("/v1/admin/govern/roles")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.GOV_ROLE_READ)
    public Result<List<Map<String, Object>>> roles(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return Result.ok(service.roles(tenantId), TraceContext.requestId(), TraceContext.traceId());
    }

    /** 导出同步上限常量（避免控制器依赖实现类内部常量）。 */
    private static final int EXPORT_LIMIT = 5000;

    private void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            auditDenied(claims, "/v1/admin/govern");
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
    }

    private static String operator() {
        TokenClaims claims = SecurityContext.claims();
        return claims == null ? "system" : String.valueOf(claims.accountId());
    }

    private static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        return request.getRemoteAddr();
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static String ownerTypeOfEntry(String entry) {
        if (entry == null) {
            return null;
        }
        return switch (entry.toUpperCase()) {
            case "MGMT", "PLATFORM" -> "PLATFORM";
            case "PARTNER", "SP" -> "SP";
            case "DM", "DIRECT" -> "DIRECT";
            default -> "MCH";
        };
    }

    /** S09 / §15.6：越权拒绝写安全事件（PERMISSION_DENIED）；未装配跳过、失败由实现方降级。 */
    private void auditDenied(TokenClaims claims, String path) {
        com.pay.milipay.contracts.govern.LogWriteApi writer =
                logWriteApiProvider == null ? null : logWriteApiProvider.getIfAvailable();
        if (writer == null) {
            return;
        }
        writer.appendSecurityEventLog(
                new com.pay.milipay.contracts.govern.LogWriteApi.SecurityEventLogEntry(
                        "PERMISSION_DENIED", "P1",
                        claims == null ? null : claims.accountId(),
                        claims == null ? null : claims.tenantId(),
                        "平台域接口越权拒绝：" + path,
                        com.pay.milipay.common.trace.TraceContext.traceId()));
    }
}
