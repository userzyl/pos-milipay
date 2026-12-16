package com.pay.milipay.settle.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.settle.controller.dto.WithdrawActionRequest;
import com.pay.milipay.settle.controller.dto.WithdrawCreateRequest;
import com.pay.milipay.settle.controller.dto.WithdrawOrderVo;
import com.pay.milipay.settle.controller.dto.WithdrawReviewRequest;
import com.pay.milipay.settle.service.WithdrawService;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 提现管理端点（V105 / §10.4，平台 + 权限码）：申请 → 双人复核 → 划付 → 回执。 */
@RestController
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class WithdrawAdminController {

    private final WithdrawService withdrawService;
    private final ObjectProvider<IdentityApi> identityApiProvider;

    public WithdrawAdminController(WithdrawService withdrawService,
                                   ObjectProvider<IdentityApi> identityApiProvider) {
        this.withdrawService = withdrawService;
        this.identityApiProvider = identityApiProvider;
    }

    @PostMapping("/v1/admin/settle/withdraws")
    @RequirePermission(PermissionCodes.FINANCE_WITHDRAW_WRITE)
    public Result<WithdrawOrderVo> create(@RequestBody WithdrawCreateRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null || request.mchNo() == null
                || request.accountNo() == null || request.amount() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(WithdrawOrderVo.of(withdrawService.create(request.tenantId(), request.mchNo(),
                request.amount(), request.accountNo(), claims.accountId())));
    }

    @PostMapping("/v1/admin/settle/withdraws/review")
    @RequirePermission(PermissionCodes.FINANCE_WITHDRAW_REVIEW)
    public Result<WithdrawOrderVo> review(@RequestBody WithdrawReviewRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null || request.withdrawNo() == null
                || request.reviewer2() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        IdentityApi identity = identityApiProvider == null ? null : identityApiProvider.getIfAvailable();
        if (identity == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "身份服务不可用，禁止复核提现");
        }
        List<String> reviewer2Roles = identity.rolesOf(request.tenantId(), request.reviewer2());
        String role1 = claims.roles().isEmpty() ? null : claims.roles().get(0);
        String role2 = reviewer2Roles.isEmpty() ? null : reviewer2Roles.get(0);
        return ok(WithdrawOrderVo.of(withdrawService.review(request.tenantId(), request.withdrawNo(),
                claims.accountId(), request.reviewer2(), role1, role2)));
    }

    @PostMapping("/v1/admin/settle/withdraws/submit")
    @RequirePermission(PermissionCodes.FINANCE_WITHDRAW_SUBMIT)
    public Result<WithdrawOrderVo> submit(@RequestBody WithdrawActionRequest request) {
        requirePlatform();
        requireAction(request);
        return ok(WithdrawOrderVo.of(withdrawService.submit(request.tenantId(), request.withdrawNo())));
    }

    @PostMapping("/v1/admin/settle/withdraws/paid")
    @RequirePermission(PermissionCodes.FINANCE_WITHDRAW_PAID)
    public Result<WithdrawOrderVo> markPaid(@RequestBody WithdrawActionRequest request) {
        requirePlatform();
        requireAction(request);
        return ok(WithdrawOrderVo.of(withdrawService.markPaid(request.tenantId(), request.withdrawNo())));
    }

    @PostMapping("/v1/admin/settle/withdraws/failed")
    @RequirePermission(PermissionCodes.FINANCE_WITHDRAW_FAILED)
    public Result<WithdrawOrderVo> markFailed(@RequestBody WithdrawActionRequest request) {
        requirePlatform();
        requireAction(request);
        return ok(WithdrawOrderVo.of(withdrawService.markFailed(request.tenantId(), request.withdrawNo(),
                request.reason() == null ? "CHANNEL_FAILED" : request.reason())));
    }

    @GetMapping("/v1/admin/settle/withdraws")
    @RequirePermission(PermissionCodes.FINANCE_WITHDRAW_READ)
    public Result<List<WithdrawOrderVo>> list(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(WithdrawOrderVo.ofList(withdrawService.list(tenantId)));
    }

    private void requireAction(WithdrawActionRequest request) {
        if (request == null || request.tenantId() == null || request.withdrawNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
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
}
