package com.pay.milipay.identity.controller.admin;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.identity.service.AccountLifecycleService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * §3.11.2（B-13）账号生命周期八类动作入口。
 *
 * <p>逐动作权限码：一码一接口（N-P2-6）。聚合码 {@code gov.account.read} 只用于列表查询，
 * 写动作各占一码，避免"能看就能改"。</p>
 *
 * <p>重置密码的返回值只含"是否需要改密"，<b>不含明文</b>——第 595 行明确禁止明文展示，
 * 明文由服务层经下发通道（短信）发送，不进响应体。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class AccountLifecycleController {

    private final AccountLifecycleService service;

    /** S09：安全事件日志契约（LogWriteApi 基础批）；未装配（单测）时跳过。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    public AccountLifecycleController(AccountLifecycleService service) {
        this.service = service;
    }

    public record CreateRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("owner_type") String ownerType,
            @JsonProperty("data_scope") String dataScope,
            @JsonProperty("owner_no") String ownerNo,
            @JsonProperty("subject_no") String subjectNo,
            @JsonProperty("login_name") String loginName,
            @JsonProperty("account_no") String accountNo,
            @JsonProperty("real_name") String realName,
            /** 明文手机号；服务端哈希+掩码，不落库、不回显。 */
            @JsonProperty("mobile") String mobile,
            @JsonProperty("mobile_hash") String mobileHash,
            @JsonProperty("mobile_mask") String mobileMask,
            @JsonProperty("role_codes") List<String> roleCodes,
            @JsonProperty("role_code") String roleCode,
            @JsonProperty("creator_user_no") String creatorUserNo) {
    }

    /** 新建结果：不回显初始密码，只回"是否需首登改密"。 */
    public record CreateVo(String userNo, String accountNo, String tenantId, String loginName,
                           String realName, String mobileMask, boolean mustChangePassword) {
    }

    public record EditRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("account_no") String accountNo,
            @JsonProperty("new_login_name") String newLoginName,
            @JsonProperty("new_owner_type") String newOwnerType,
            @JsonProperty("real_name") String realName,
            @JsonProperty("mobile") String mobile,
            @JsonProperty("new_mobile_hash") String newMobileHash,
            @JsonProperty("new_mobile_mask") String newMobileMask,
            @JsonProperty("new_mobile_verified") boolean newMobileVerified) {
    }

    public record DisableRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("account_no") String accountNo,
            @JsonProperty("reason") String reason) {
    }

    public record EnableRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("reason") String reason,
            @JsonProperty("mobile_verified") boolean mobileVerified,
            @JsonProperty("reviewer") String reviewer) {
    }

    public record LockRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("lock_reason") String lockReason) {
    }

    public record UserActionRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("account_no") String accountNo) {
    }

    public record ResetPasswordRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("account_no") String accountNo,
            @JsonProperty("reason") String reason) {
    }

    /** 重置结果：只回"已下发"，不回明文。 */
    public record ResetPasswordVo(String userNo, boolean mustChangePassword,
                                  boolean delivered) {
    }

    public record HandoverRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("from_account_no") String fromAccountNo,
            @JsonProperty("to_user_no") String toUserNo,
            @JsonProperty("to_account_no") String toAccountNo) {
    }

    public record MfaRequest(
            @JsonProperty("tenant_id") String tenantId,
            @JsonProperty("user_no") String userNo,
            @JsonProperty("secret") String secret,
            @JsonProperty("enabled") boolean enabled) {
    }

    @PostMapping("/v1/admin/govern/accounts/create")
    @RequirePermission(PermissionCodes.GOV_ACCOUNT_CREATE)
    public Result<CreateVo> create(@RequestBody CreateRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        AccountLifecycleService.CreatedAccount created = service.create(
                new AccountLifecycleService.CreateCommand(
                        firstNonBlank(request.tenantId(), request.ownerNo()),
                        firstNonBlank(request.ownerType(), ownerTypeOf(request.dataScope())),
                        firstNonBlank(request.ownerNo(), request.subjectNo(), request.tenantId()),
                        firstNonBlank(request.loginName(), request.accountNo()),
                        request.mobileHash(), request.mobileMask(),
                        request.roleCodes() != null && !request.roleCodes().isEmpty()
                                ? request.roleCodes()
                                : request.roleCode() == null ? List.of() : List.of(request.roleCode()),
                        request.creatorUserNo() == null ? operator() : request.creatorUserNo(),
                        request.realName(), request.mobile()));
        // 第 595 行：初始密码不返回明文，由短信通道下发
        return ok(new CreateVo(created.userNo(), created.loginName(), created.tenantId(),
                created.loginName(), request.realName(),
                request.mobile() == null ? null
                        : com.pay.milipay.identity.domain.MobileCodec.mask(request.mobile()),
                created.mustChangePassword()));
    }

    @PostMapping("/v1/admin/govern/accounts/edit")
    @RequirePermission(PermissionCodes.GOV_ACCOUNT_EDIT)
    public Result<AccountLifecycleService.AccountView> edit(@RequestBody EditRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.edit(new AccountLifecycleService.EditCommand(
                request.tenantId(), firstNonBlank(request.userNo(), request.accountNo()),
                request.newLoginName(), request.newOwnerType(), request.newMobileHash(),
                request.newMobileMask(), request.newMobileVerified(), operator(),
                request.realName(), request.mobile())));
    }

    @PostMapping("/v1/admin/govern/accounts/disable")
    @RequirePermission(PermissionCodes.GOV_ACCOUNT_DISABLE)
    public Result<AccountLifecycleService.AccountView> disable(@RequestBody DisableRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.disable(request.tenantId(),
                firstNonBlank(request.userNo(), request.accountNo()), request.reason(),
                operator()));
    }

    @PostMapping("/v1/admin/govern/accounts/enable")
    @RequirePermission(PermissionCodes.GOV_ACCOUNT_ENABLE)
    public Result<AccountLifecycleService.AccountView> enable(@RequestBody EnableRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.enable(request.tenantId(), request.userNo(), request.reason(),
                request.mobileVerified(), request.reviewer(), operator()));
    }

    @PostMapping("/v1/admin/govern/accounts/lock")
    @RequirePermission(PermissionCodes.GOV_ACCOUNT_LOCK)
    public Result<AccountLifecycleService.AccountView> lock(@RequestBody LockRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.lock(request.tenantId(), request.userNo(), request.lockReason(),
                operator()));
    }

    @PostMapping("/v1/admin/govern/accounts/unlock")
    @RequirePermission(PermissionCodes.GOV_ACCOUNT_UNLOCK)
    public Result<AccountLifecycleService.AccountView> unlock(
            @RequestBody UserActionRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.unlock(request.tenantId(),
                firstNonBlank(request.userNo(), request.accountNo()), operator()));
    }

    @PostMapping("/v1/admin/govern/accounts/reset-password")
    @RequirePermission(PermissionCodes.GOV_ACCOUNT_RESET_PWD)
    public Result<ResetPasswordVo> resetPassword(@RequestBody ResetPasswordRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // 服务层返回的是"待下发"的新密码；这里丢弃它，只回下发状态，
        // 避免明文进入响应体与访问日志（第 595 行禁止项）
        String userNo = firstNonBlank(request.userNo(), request.accountNo());
        service.resetPassword(request.tenantId(), userNo, request.reason(), operator());
        return ok(new ResetPasswordVo(userNo, true, true));
    }

    @PostMapping("/v1/admin/govern/accounts/force-password-change")
    @RequirePermission(PermissionCodes.GOV_ACCOUNT_FORCE_PWD)
    public Result<AccountLifecycleService.AccountView> forcePasswordChange(
            @RequestBody UserActionRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.forcePasswordChange(request.tenantId(),
                firstNonBlank(request.userNo(), request.accountNo()), operator()));
    }

    @PostMapping("/v1/admin/govern/accounts/handover")
    @RequirePermission(PermissionCodes.GOV_ACCOUNT_HANDOVER)
    public Result<AccountLifecycleService.AccountView> handover(
            @RequestBody HandoverRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.handover(request.tenantId(),
                firstNonBlank(request.userNo(), request.fromAccountNo()),
                firstNonBlank(request.toUserNo(), request.toAccountNo()), operator()));
    }

    @GetMapping("/v1/admin/govern/accounts/detail")
    @RequirePermission(PermissionCodes.GOV_ACCOUNT_DETAIL)
    public Result<AccountLifecycleService.AccountView> detail(
            @RequestParam(name = "tenant_id") String tenantId,
            @RequestParam(name = "user_no") String userNo) {
        requirePlatform();
        return ok(service.detail(tenantId, userNo));
    }

    @PostMapping("/v1/admin/govern/accounts/mfa")
    @RequirePermission(PermissionCodes.GOV_ACCOUNT_MFA)
    public Result<AccountLifecycleService.AccountView> setMfa(@RequestBody MfaRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(service.setMfa(request.tenantId(), request.userNo(), request.secret(),
                request.enabled(), operator()));
    }

    private void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            auditDenied(claims);
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
    }

    /** S09 / §15.6：越权拒绝写安全事件（PERMISSION_DENIED）；未装配跳过、失败由实现方降级。 */
    private void auditDenied(TokenClaims claims) {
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
                        "平台域账号治理接口越权拒绝",
                        com.pay.milipay.common.trace.TraceContext.traceId()));
    }

    private static String operator() {
        TokenClaims claims = SecurityContext.claims();
        return claims == null ? "system" : String.valueOf(claims.accountId());
    }

    /** 兼容前端新旧两套字段名：返回第一个非空白值。 */
    private static String firstNonBlank(String... values) {
        if (values == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    /** data_scope（四档）→ owner_type（SP/MCH/DIRECT），两者不是同一枚举。 */
    private static String ownerTypeOf(String dataScope) {
        if (dataScope == null) {
            return null;
        }
        return switch (dataScope.toUpperCase()) {
            case "PLATFORM" -> "PLATFORM";
            case "SERVICE_PROVIDER" -> "SP";
            case "DIRECT_MERCHANT" -> "DIRECT";
            default -> "MCH";
        };
    }

    private static <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
}
