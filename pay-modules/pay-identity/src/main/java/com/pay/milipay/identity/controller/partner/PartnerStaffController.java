package com.pay.milipay.identity.controller.partner;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.identity.service.IdentityAdminService;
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
 * 服务商端子账号与角色（§5.6.3 / §18.1）。
 *
 * <p>数据域固定为 {@code SERVICE_PROVIDER} 子集：租户只取令牌，入参 tenant_id 一律忽略；
 * 角色只能从平台白名单选择，不得含平台专属码（渠道配置/成本/路由/密钥重置）。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class PartnerStaffController {

    public record StaffCreateRequest(String loginName, String roleCode) {
    }

    public record StaffRoleRequest(String userNo, String roleCode) {
    }

    public record StaffStatusRequest(String userNo, String status) {
    }

    private final IdentityAdminService service;

    public PartnerStaffController(IdentityAdminService service) {
        this.service = service;
    }

    @GetMapping("/v1/partner/staff")
    @RequirePermission(PermissionCodes.SP_STAFF_READ)
    public Result<PageResult<Map<String, Object>>> staff(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        TokenClaims claims = requireServiceProvider();
        return Result.ok(service.accounts(claims.tenantId(), status, keyword, page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/partner/roles")
    @RequirePermission(PermissionCodes.SP_STAFF_READ)
    public Result<List<Map<String, Object>>> roles() {
        TokenClaims claims = requireServiceProvider();
        return Result.ok(service.roles(claims.tenantId()), TraceContext.requestId(),
                TraceContext.traceId());
    }

    @PostMapping("/v1/partner/staff")
    @RequirePermission(PermissionCodes.SP_STAFF_CREATE)
    public Result<Map<String, Object>> create(@RequestBody StaffCreateRequest request) {
        TokenClaims claims = requireServiceProvider();
        if (request == null || request.loginName() == null || request.roleCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.createStaff(claims.tenantId(), request.loginName(),
                        request.roleCode(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/partner/staff/role")
    @RequirePermission(PermissionCodes.SP_STAFF_ROLE)
    public Result<Map<String, Object>> changeRole(@RequestBody StaffRoleRequest request) {
        TokenClaims claims = requireServiceProvider();
        if (request == null || request.userNo() == null || request.roleCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.updateStaffRole(claims.tenantId(), request.userNo(),
                        request.roleCode(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/partner/staff/status")
    @RequirePermission(PermissionCodes.SP_STAFF_STATUS)
    public Result<Map<String, Object>> changeStatus(@RequestBody StaffStatusRequest request) {
        TokenClaims claims = requireServiceProvider();
        if (request == null || request.userNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.updateStaffStatus(claims.tenantId(), request.userNo(),
                        request.status() == null ? "DISABLED" : request.status()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requireServiceProvider() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.SERVICE_PROVIDER
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
