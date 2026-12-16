package com.pay.milipay.govern.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.govern.service.DualConfirmationService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 双人确认入口（M07）：发起、确认、查询。资金类任务/对账处置复用本入口。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class DualConfirmationController {

    private final DualConfirmationService service;

    public DualConfirmationController(DualConfirmationService service) {
        this.service = service;
    }

    public record InitiateRequest(String scene, String bizKey, String summary) {
    }

    public record DecideRequest(boolean approve) {
    }

    @PostMapping("/v1/admin/dual-confirm/initiate")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.GOVERN_DUALCONFIRM_INITIATE)
    public Result<Long> initiate(@RequestBody InitiateRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        Long id = service.initiate(request.scene(), request.bizKey(),
                claims.accountId(), request.summary());
        return Result.ok(id, TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/dual-confirm/{id}/decide")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.GOVERN_DUALCONFIRM_DECIDE)
    public Result<Void> decide(@PathVariable("id") Long id, @RequestBody DecideRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // M07：确认人除通用确认码外，还必须具备被确认业务本身的权限码（"两道门"）。
        String scene = service.detail(id).scene();
        String required = SCENE_PERMISSION.get(scene);
        if (required != null && (claims.permissions() == null
                || !claims.permissions().contains(required))) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "缺少业务权限: " + required);
        }
        service.decide(id, claims.accountId(), claims.sessionId(), request.approve());
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    /** 场景 → 业务权限码（M07 文档：确认人须具备同权限码）。 */
    private static final java.util.Map<String, String> SCENE_PERMISSION = java.util.Map.of(
            "JOB_EXECUTE", com.pay.milipay.contracts.identity.PermissionCodes.JOB_EXECUTE,
            "RECON_DIFF_HANDLE", com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_RECON_DIFF_HANDLE,
            "SETTLE_ACCOUNT_REVIEW", com.pay.milipay.contracts.identity.PermissionCodes.SETTLE_ACCOUNT_REVIEW,
            "PROFIT_BALANCE_HANDLE", com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PROFITBILL_LEGACYHANDLE,
            "CHANNEL_MAPPING_MIGRATE", com.pay.milipay.contracts.identity.PermissionCodes.CHANNEL_MAPPING_MIGRATE);

    @GetMapping("/v1/admin/dual-confirm/{id}")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.GOVERN_DUALCONFIRM_READ)
    public Result<DualConfirmationService.View> detail(@PathVariable("id") Long id) {
        requirePlatform();
        return Result.ok(service.detail(id), TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
