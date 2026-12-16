package com.pay.milipay.channel.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.channel.AlipayAuthTokenApi;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** F15 阶段 2：支付宝授权令牌管理入口（平台主体；刷新仅人工触发）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class AlipayAuthAdminController {

    private final AlipayAuthTokenApi tokenApi;

    public AlipayAuthAdminController(AlipayAuthTokenApi tokenApi) {
        this.tokenApi = tokenApi;
    }

    @PostMapping("/v1/admin/channel-auth/request")
    @RequirePermission(PermissionCodes.CHANNEL_AUTHTOKEN_REQUEST)
    public Result<AlipayAuthTokenApi.AuthRequestView> request(@RequestBody AuthRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(tokenApi.createRequest(request.tenantId(), request.mchNo(),
                        request.spNo(), request.sourceNo(), request.redirectUri()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel-auth/{authRequestNo}/complete")
    @RequirePermission(PermissionCodes.CHANNEL_AUTHTOKEN_COMPLETE)
    public Result<Void> complete(@PathVariable("authRequestNo") String authRequestNo,
                                 @RequestBody CompleteRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        tokenApi.completeRequest(request.tenantId(), authRequestNo, request.appAuthToken(),
                request.appRefreshToken(), request.authAppId(), request.reExpiresIn());
        return Result.ok(null, TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * P1-24 ①：官方换取端点（平台主体）。人工 complete 端点保留为兜底不删。
     * N7 未核实：授权/解除授权通知事件监听待官方核实后另行实现（见契约注释）。
     */
    @PostMapping("/v1/admin/channel-auth/{authRequestNo}/exchange")
    @RequirePermission(PermissionCodes.CHANNEL_AUTHTOKEN_EXCHANGE)
    public Result<Void> exchange(@PathVariable("authRequestNo") String authRequestNo,
                                 @RequestBody ExchangeRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        tokenApi.exchange(request.tenantId(), authRequestNo, request.appAuthCode());
        return Result.ok(null, TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel-auth/refresh")
    @RequirePermission(PermissionCodes.CHANNEL_AUTHTOKEN_REFRESH)
    public Result<Void> refresh(@RequestBody RefreshRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        tokenApi.refresh(request.tenantId(), request.mchNo(), "ALIPAY", request.sourceNo(),
                request.appAuthToken(), request.appRefreshToken(), request.reExpiresIn());
        return Result.ok(null, TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel-auth/revoke")
    @RequirePermission(PermissionCodes.CHANNEL_AUTHTOKEN_REVOKE)
    public Result<Void> revoke(@RequestBody TenantMchSource request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        tokenApi.markRevoked(request.tenantId(), request.mchNo(), "ALIPAY", request.sourceNo());
        return Result.ok(null, TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/channel-auth/status")
    @RequirePermission(PermissionCodes.CHANNEL_AUTHTOKEN_READ)
    public Result<AlipayAuthTokenApi.TokenStatus> status(
            @RequestParam("tenant_id") String tenantId,
            @RequestParam("mch_no") String mchNo,
            @RequestParam("source_no") String sourceNo) {
        requirePlatform();
        return Result.ok(tokenApi.status(tenantId, mchNo, "ALIPAY", sourceNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    public record AuthRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_id") String tenantId,
            @com.fasterxml.jackson.annotation.JsonProperty("mch_no") String mchNo,
            @com.fasterxml.jackson.annotation.JsonProperty("sp_no") String spNo,
            @com.fasterxml.jackson.annotation.JsonProperty("source_no") String sourceNo,
            @com.fasterxml.jackson.annotation.JsonProperty("redirect_uri") String redirectUri) {
    }

    public record CompleteRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_id") String tenantId,
            @com.fasterxml.jackson.annotation.JsonProperty("app_auth_token") String appAuthToken,
            @com.fasterxml.jackson.annotation.JsonProperty("app_refresh_token") String appRefreshToken,
            @com.fasterxml.jackson.annotation.JsonProperty("auth_app_id") String authAppId,
            @com.fasterxml.jackson.annotation.JsonProperty("re_expires_in") Long reExpiresIn) {
    }

    public record ExchangeRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_id") String tenantId,
            @com.fasterxml.jackson.annotation.JsonProperty("app_auth_code") String appAuthCode) {
    }

    public record RefreshRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_id") String tenantId,
            @com.fasterxml.jackson.annotation.JsonProperty("mch_no") String mchNo,
            @com.fasterxml.jackson.annotation.JsonProperty("source_no") String sourceNo,
            @com.fasterxml.jackson.annotation.JsonProperty("app_auth_token") String appAuthToken,
            @com.fasterxml.jackson.annotation.JsonProperty("app_refresh_token") String appRefreshToken,
            @com.fasterxml.jackson.annotation.JsonProperty("re_expires_in") Long reExpiresIn) {
    }

    public record TenantMchSource(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_id") String tenantId,
            @com.fasterxml.jackson.annotation.JsonProperty("mch_no") String mchNo,
            @com.fasterxml.jackson.annotation.JsonProperty("source_no") String sourceNo) {
    }
}
