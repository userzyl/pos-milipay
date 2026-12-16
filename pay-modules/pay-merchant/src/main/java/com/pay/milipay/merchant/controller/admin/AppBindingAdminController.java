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
import com.pay.milipay.merchant.service.AppBindingService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 应用绑定（§6.7）：一应用只绑一商户；解绑前查在途。 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class AppBindingAdminController {

    private final AppBindingService appBindingService;

    public AppBindingAdminController(AppBindingService appBindingService) {
        this.appBindingService = appBindingService;
    }

    public record BindRequest(@JsonProperty("tenant_id") String tenantId,
                              @JsonProperty("mch_no") String mchNo,
                              @JsonProperty("app_id") String appId,
                              @JsonProperty("app_name") String appName,
                              @JsonProperty("notify_url") String notifyUrl,
                              @JsonProperty("ip_whitelist") String ipWhitelist,
                              @JsonProperty("scene_codes") String sceneCodes) {
    }

    public record UnbindRequest(@JsonProperty("tenant_id") String tenantId,
                                @JsonProperty("mch_no") String mchNo,
                                @JsonProperty("app_id") String appId) {
    }

    @PostMapping("/v1/admin/mch/app/bind")
    @RequirePermission(PermissionCodes.MERCHANT_APP_WRITE)
    public Result<AppBindingService.BindView> bind(@RequestBody BindRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(appBindingService.bind(new AppBindingService.BindCommand(
                        request.tenantId(), request.mchNo(), request.appId(), request.appName(),
                        request.notifyUrl(), request.ipWhitelist(), request.sceneCodes(),
                        claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/mch/app/unbind")
    @RequirePermission(PermissionCodes.MERCHANT_APP_WRITE)
    public Result<AppBindingService.BindView> unbind(@RequestBody UnbindRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null || request.mchNo() == null
                || request.appId() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(appBindingService.unbind(request.tenantId(), request.mchNo(),
                        request.appId(), claims.accountId()),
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
