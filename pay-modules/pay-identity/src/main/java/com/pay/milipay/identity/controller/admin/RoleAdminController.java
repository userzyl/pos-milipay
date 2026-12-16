package com.pay.milipay.identity.controller.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.identity.service.RoleManagementService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户自建角色写入口（§3.9 / §3.11.4）。
 *
 * <p>租户管理员只能操作本租户角色；平台域可指定 tenant_id 代为排障，但同样受
 * 白名单/子集/互斥约束，不允许把平台专属权限下放。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class RoleAdminController {

    private final RoleManagementService service;

    public RoleAdminController(RoleManagementService service) {
        this.service = service;
    }

    public record RoleCreateRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("role_code") String roleCode,
            @JsonProperty("role_name") String roleName,
            @JsonProperty("remark") String remark,
            @JsonProperty("perm_codes") List<String> permCodes) {
    }

    public record RoleUpdateRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("role_code") String roleCode,
            @JsonProperty("role_name") String roleName,
            @JsonProperty("remark") String remark,
            @JsonProperty("perm_codes") List<String> permCodes) {
    }

    public record RoleStatusRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("role_code") String roleCode) {
    }

    @GetMapping("/v1/admin/govern/roles/managed")
    @RequirePermission(PermissionCodes.GOV_ROLE_READ)
    public Result<List<Map<String, Object>>> list(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        return ok(service.list(resolveTenant(tenantId)));
    }

    /** 平台已发布权限点白名单：租户只能从这里勾选（§3.9）。 */
    @GetMapping("/v1/admin/govern/roles/permissions")
    @RequirePermission(PermissionCodes.GOV_ROLE_READ)
    public Result<List<String>> permissions() {
        return ok(service.publishedPermissions());
    }

    @PostMapping("/v1/admin/govern/roles/create")
    @RequirePermission(PermissionCodes.GOV_ROLE_CREATE)
    public Result<Map<String, Object>> create(@RequestBody RoleCreateRequest request) {
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.create(resolveTenant(request.tenantId()), ownerType(),
                request.roleCode(), request.roleName(), request.remark(), request.permCodes(),
                operator()));
    }

    @PostMapping("/v1/admin/govern/roles/update")
    @RequirePermission(PermissionCodes.GOV_ROLE_EDIT)
    public Result<Map<String, Object>> update(@RequestBody RoleUpdateRequest request) {
        if (request == null || request.roleCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.update(resolveTenant(request.tenantId()), request.roleCode(),
                request.roleName(), request.remark(), request.permCodes(), operator()));
    }

    @PostMapping("/v1/admin/govern/roles/disable")
    @RequirePermission(PermissionCodes.GOV_ROLE_DISABLE)
    public Result<Map<String, Object>> disable(@RequestBody RoleStatusRequest request) {
        if (request == null || request.roleCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.disable(resolveTenant(request.tenantId()), request.roleCode(), operator()));
    }

    @PostMapping("/v1/admin/govern/roles/enable")
    @RequirePermission(PermissionCodes.GOV_ROLE_EDIT)
    public Result<Map<String, Object>> enable(@RequestBody RoleStatusRequest request) {
        if (request == null || request.roleCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.enable(resolveTenant(request.tenantId()), request.roleCode(), operator()));
    }

    /** 角色不可物理删除：显式返回拒绝，引导走停用（§3.9）。 */
    @PostMapping("/v1/admin/govern/roles/delete")
    @RequirePermission(PermissionCodes.GOV_ROLE_DISABLE)
    public Result<Void> delete(@RequestBody RoleStatusRequest request) {
        if (request == null || request.roleCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                "角色不可删除，只能停用；停用前必须迁移持有账号（§3.9）");
    }

    @GetMapping("/v1/admin/govern/roles/versions")
    @RequirePermission(PermissionCodes.GOV_ROLE_VERSION)
    public Result<List<Map<String, Object>>> versions(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "role_code") String roleCode) {
        return ok(service.versions(resolveTenant(tenantId), roleCode));
    }

    /** 平台域可指定 tenant_id；租户域强制取令牌租户，忽略入参（§3.13.2）。 */
    private static String resolveTenant(String requested) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        if (claims.dataScope() == DataScope.PLATFORM) {
            if (requested == null || requested.isBlank()) {
                throw new BizException(CommonErrorCode.PARAM_MISSING, "平台操作需指定 tenant_id");
            }
            return requested;
        }
        return claims.tenantId();
    }

    private static String ownerType() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) {
            return null;
        }
        return switch (claims.dataScope()) {
            case SERVICE_PROVIDER -> "SP";
            case DIRECT_MERCHANT -> "DIRECT";
            case MERCHANT -> "MCH";
            default -> "PLATFORM";
        };
    }

    private static String operator() {
        TokenClaims claims = SecurityContext.claims();
        return claims == null ? "system" : String.valueOf(claims.accountId());
    }

    private static <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
}
