package com.pay.milipay.merchant.controller.merchant;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.service.MerchantEntityService;
import com.pay.milipay.merchant.service.AppCredentialService;

import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 商户端门店/终端/应用（P-MC-07/08/09）：tenant 只取令牌，类型固定。 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantEntitySelfController {

    public record StatusRequest(Long id, String status) {}
    public record UnbindRequest(Long id) {}
    public record AppRotateRequest(String appId) {}
    public record AppStatusRequest(String appId, String status) {}

    private final MerchantEntityService service;
    private final AppCredentialService appCredentialService;

    public MerchantEntitySelfController(MerchantEntityService service,
                                        AppCredentialService appCredentialService) {
        this.service = service;
        this.appCredentialService = appCredentialService;
    }

    @GetMapping("/v1/mch/stores")
    @RequirePermission(PermissionCodes.MCH_STORE_READ)
    public Result<List<?>> stores() {
        return Result.ok(service.list("store", requireMerchant().tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/stores")
    @RequirePermission(PermissionCodes.MCH_STORE_WRITE)
    public Result<Object> saveStore(@RequestBody Map<String, Object> body) {
        return Result.ok(service.save("store", body, requireMerchant().tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/mch/terminals")
    @RequirePermission(PermissionCodes.MCH_TERMINAL_READ)
    public Result<List<?>> terminals() {
        return Result.ok(service.list("terminal", requireMerchant().tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/terminals")
    @RequirePermission(PermissionCodes.MCH_TERMINAL_WRITE)
    public Result<Object> saveTerminal(@RequestBody Map<String, Object> body) {
        return Result.ok(service.save("terminal", body, requireMerchant().tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/mch/apps")
    @RequirePermission(PermissionCodes.MCH_APP_READ)
    public Result<List<Map<String, Object>>> apps() {
        return Result.ok(service.listApps(requireMerchant().tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/apps")
    @RequirePermission(PermissionCodes.MCH_APP_WRITE)
    public Result<Object> saveApp(@RequestBody Map<String, Object> body) {
        return Result.ok(service.save("mch_app", body, requireMerchant().tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/stores/status")
    @RequirePermission(PermissionCodes.MCH_STORE_STATUS)
    public Result<Object> storeStatus(@RequestBody StatusRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.id() == null) throw new BizException(CommonErrorCode.PARAM_MISSING);
        return Result.ok(service.updateStatus("store", request.id(), claims.tenantId(),
                request.status() == null ? "DISABLED" : request.status()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/terminals/unbind")
    @RequirePermission(PermissionCodes.MCH_TERMINAL_UNBIND)
    public Result<Object> terminalUnbind(@RequestBody UnbindRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.id() == null) throw new BizException(CommonErrorCode.PARAM_MISSING);
        return Result.ok(service.unbindTerminal(request.id(), claims.tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/apps/rotate")
    @RequirePermission(PermissionCodes.MCH_APP_ROTATE)
    public Result<Map<String, Object>> appRotate(@RequestBody AppRotateRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.appId() == null) throw new BizException(CommonErrorCode.PARAM_MISSING);
        AppCredentialService.SecretView secret =
                appCredentialService.rotateSecret(claims.tenantId(), request.appId());
        return Result.ok(Map.of("appId", secret.appId(), "secretId", secret.secretId(),
                        "secretTail", secret.secretTail()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/apps/status")
    @RequirePermission(PermissionCodes.MCH_APP_STATUS)
    public Result<Object> appStatus(@RequestBody AppStatusRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.appId() == null) throw new BizException(CommonErrorCode.PARAM_MISSING);
        return Result.ok(service.updateAppStatus(claims.tenantId(), request.appId(),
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
