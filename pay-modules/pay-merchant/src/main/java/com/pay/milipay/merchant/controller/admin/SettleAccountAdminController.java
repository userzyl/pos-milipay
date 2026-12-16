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
import com.pay.milipay.merchant.service.SettleAccountService;
import com.pay.milipay.merchant.service.SettleAccountService.AccountView;
import com.pay.milipay.merchant.service.SettleAccountService.OwnerView;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * F09：结算账户专用管理端（申请 / 复核 / 查询）。
 *
 * <p>通用 CRUD 与直连更新接口不再能改结算账户；复核必须由另一登录会话通过双人确认单完成。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class SettleAccountAdminController {

    private final SettleAccountService service;

    public SettleAccountAdminController(SettleAccountService service) {
        this.service = service;
    }

    public record ApplyRequest(@JsonProperty("tenant_id") String tenantId,
                               @JsonProperty("owner_type") String ownerType,
                               @JsonProperty("owner_no") String ownerNo,
                               @JsonProperty("bank_name") String bankName,
                               @JsonProperty("account_name") String accountName,
                               @JsonProperty("account_no") String accountNo,
                               @JsonProperty("remark") String remark) {
    }

    public record ReviewRequest(@JsonProperty("tenant_id") String tenantId,
                                @JsonProperty("account_id") String accountId,
                                @JsonProperty("confirmation_id") Long confirmationId) {
    }

    @PostMapping("/v1/admin/settle-account/apply")
    @RequirePermission(PermissionCodes.SETTLE_ACCOUNT_WRITE)
    public Result<AccountView> apply(@RequestBody ApplyRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.apply(new SettleAccountService.ApplyCommand(
                        request.tenantId(), request.ownerType(), request.ownerNo(),
                        request.bankName(), request.accountName(), request.accountNo(),
                        claims.accountId(), request.remark())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/settle-account/review")
    @RequirePermission(PermissionCodes.SETTLE_ACCOUNT_REVIEW)
    public Result<AccountView> review(@RequestBody ReviewRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.review(new SettleAccountService.ReviewCommand(
                        request.tenantId(), request.accountId(), request.confirmationId(),
                        claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/settle-account")
    @RequirePermission(PermissionCodes.SETTLE_ACCOUNT_READ)
    public Result<OwnerView> query(@RequestParam("tenant_id") String tenantId,
                                   @RequestParam("owner_type") String ownerType,
                                   @RequestParam("owner_no") String ownerNo) {
        requirePlatform();
        return Result.ok(service.query(tenantId, ownerType, ownerNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
