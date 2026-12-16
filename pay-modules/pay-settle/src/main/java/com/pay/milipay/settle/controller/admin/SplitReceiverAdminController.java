package com.pay.milipay.settle.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.settle.controller.dto.SplitReceiverAuthRequest;
import com.pay.milipay.settle.controller.dto.SplitReceiverCreateRequest;
import com.pay.milipay.settle.controller.dto.SplitReceiverVo;
import com.pay.milipay.settle.repository.model.SplitReceiverPO;
import com.pay.milipay.settle.service.SplitReceiverManageService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 分账接收方建档/授权/准入管理端点（V105 / §10.2，平台 + 权限码）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SplitReceiverAdminController {

    private final SplitReceiverManageService manageService;

    public SplitReceiverAdminController(SplitReceiverManageService manageService) {
        this.manageService = manageService;
    }

    /** 建档（默认未授权 auth_status=PENDING；准入校验见 SplitReceiverManageService）。 */
    @PostMapping("/v1/admin/settle/split-receivers")
    @RequirePermission(PermissionCodes.FINANCE_SPLITRECEIVER_WRITE)
    public Result<SplitReceiverVo> create(@RequestBody SplitReceiverCreateRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        SplitReceiverManageService.CreateCommand command = new SplitReceiverManageService.CreateCommand(
                request.tenantId(), request.receiverNo(), request.receiverType(), request.merchantNo(),
                request.receiverName(), request.businessLicenseNo(), request.corporateAccountNo(),
                request.idCardNo(), request.bankCardNo(), request.faceVerified(),
                request.taxWithholdType(), request.taxWithholdBy(), request.annualCapFen(),
                request.channelCapBp(), request.merchantCapBp(), request.riskCapBp(),
                request.authRef(), claims.accountId());
        return ok(SplitReceiverVo.of(manageService.create(command)));
    }

    /** 授权状态变更（AUTHORIZED / REVOKED；协议变更须重新授权）。 */
    @PostMapping("/v1/admin/settle/split-receivers/auth")
    @RequirePermission(PermissionCodes.FINANCE_SPLITRECEIVER_AUTH)
    public Result<SplitReceiverVo> updateAuth(@RequestBody SplitReceiverAuthRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null || request.receiverNo() == null
                || request.authStatus() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(SplitReceiverVo.of(manageService.updateAuth(request.tenantId(), request.receiverNo(),
                request.authStatus(), request.authRef(), claims.accountId())));
    }

    /** 列表（tenant_id 为空时跨租户全量，仅平台管理端）。 */
    @GetMapping("/v1/admin/settle/split-receivers")
    @RequirePermission(PermissionCodes.FINANCE_SPLITRECEIVER_READ)
    public Result<List<SplitReceiverVo>> list(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(SplitReceiverVo.ofList(manageService.list(tenantId)));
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
