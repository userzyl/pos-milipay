package com.pay.milipay.identity.controller.merchant;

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
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 商户端员工/账号只读（P-MC-10）：只看本租户。 */
@RestController
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class MerchantStaffController {

    public record StaffCreateRequest(String loginName, String roleCode) {}
    public record StaffRoleRequest(String userNo, String roleCode) {}
    public record StaffStatusRequest(String userNo, String status) {}

    private final IdentityAdminService service;

    public MerchantStaffController(IdentityAdminService service) {
        this.service = service;
    }

    @GetMapping("/v1/mch/staff")
    @RequirePermission(PermissionCodes.MCH_STAFF_READ)
    public Result<PageResult<Map<String, Object>>> staff(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        TokenClaims claims = requireMerchant();
        return Result.ok(service.accounts(claims.tenantId(), status, keyword, page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/staff")
    @RequirePermission(PermissionCodes.MCH_STAFF_CREATE)
    public Result<Map<String, Object>> create(@RequestBody StaffCreateRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.loginName() == null || request.roleCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.createStaff(claims.tenantId(), request.loginName(),
                        request.roleCode(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/staff/role")
    @RequirePermission(PermissionCodes.MCH_STAFF_ROLE)
    public Result<Map<String, Object>> changeRole(@RequestBody StaffRoleRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.userNo() == null || request.roleCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.updateStaffRole(claims.tenantId(), request.userNo(),
                        request.roleCode(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/staff/status")
    @RequirePermission(PermissionCodes.MCH_STAFF_STATUS)
    public Result<Map<String, Object>> changeStatus(@RequestBody StaffStatusRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.userNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.updateStaffStatus(claims.tenantId(), request.userNo(),
                        request.status() == null ? "DISABLED" : request.status()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requireMerchant() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.MERCHANT
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
