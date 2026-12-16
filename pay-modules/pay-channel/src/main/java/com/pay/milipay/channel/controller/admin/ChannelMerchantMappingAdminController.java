package com.pay.milipay.channel.controller.admin;

import com.pay.milipay.channel.service.ChannelMerchantMappingService;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.channel.ChannelMerchantMappingApi;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * P-D1：商户 × 渠道 × 号源映射台账管理入口。
 *
 * <p>本期只对平台主体开放（fail-closed）：服务商/商户自助视角与数据域裁剪
 * 待 S02 路由过滤一并接入。所有查询按 {@code tenant_id} 精确限定，不做全表扫描。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelMerchantMappingAdminController {

    private final ChannelMerchantMappingService service;

    public ChannelMerchantMappingAdminController(ChannelMerchantMappingService service) {
        this.service = service;
    }

    @PostMapping("/v1/admin/channel-mapping")
    @RequirePermission(PermissionCodes.MERCHANT_CHANNELMAPPING_WRITE)
    public Result<ChannelMerchantMappingApi.MappingSnapshot> register(
            @RequestBody RegisterRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.register(new ChannelMerchantMappingService.RegisterCommand(
                        request.tenantId(), request.mchNo(), request.spNo(), request.channelCode(),
                        request.sourceNo(), request.channelMerchantId(), request.subAppid(),
                        request.authAppId(), request.reportStatus(), request.scenes(),
                        request.appAuthToken(), request.tokenReExpiresAt(), claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel-mapping/{id}/status")
    @RequirePermission(PermissionCodes.MERCHANT_CHANNELMAPPING_STATUS)
    public Result<ChannelMerchantMappingApi.MappingSnapshot> changeStatus(
            @PathVariable("id") Long id, @RequestBody StatusRequest request) {
        requirePlatform();
        if (request == null || request.status() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.markStatus(request.tenantId(), id, request.status()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel-mapping/{id}/expire")
    @RequirePermission(PermissionCodes.MERCHANT_CHANNELMAPPING_EXPIRE)
    public Result<ChannelMerchantMappingApi.MappingSnapshot> expire(
            @PathVariable("id") Long id, @RequestBody TenantRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.expire(request.tenantId(), id),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/channel-mapping/{id}/token")
    @RequirePermission(PermissionCodes.MERCHANT_CHANNELMAPPING_TOKEN)
    public Result<ChannelMerchantMappingApi.MappingSnapshot> saveToken(
            @PathVariable("id") Long id, @RequestBody TokenRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(service.saveToken(request.tenantId(), id, request.appAuthToken(),
                        request.appRefreshToken(), request.reExpiresAt(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** P-D1：存量凭证 → 台账迁移预览（只读）。 */
    @GetMapping("/v1/admin/channel-mapping/migrate-preview")
    @RequirePermission(PermissionCodes.CHANNEL_MAPPING_PREVIEW)
    public Result<List<ChannelMerchantMappingService.MigrationDraft>> migratePreview(
            @RequestParam("sp_no") String spNo) {
        requirePlatform();
        return Result.ok(service.previewFromCredential(spNo), TraceContext.requestId(),
                TraceContext.traceId());
    }

    /** P-D1：执行存量迁移；必须携带已由另一人确认的 confirmation_id。 */
    @PostMapping("/v1/admin/channel-mapping/migrate-from-credential")
    @RequirePermission(PermissionCodes.CHANNEL_MAPPING_MIGRATE)
    public Result<ChannelMerchantMappingService.MigrationResult> migrateFromCredential(
            @RequestBody MigrationRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.spNo() == null || request.spNo().isBlank()
                || request.confirmationId() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "sp_no 与 confirmation_id 必填");
        }
        return Result.ok(service.migrateFromCredential(request.spNo(),
                        request.confirmationId(), claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/channel-mapping")
    @RequirePermission(PermissionCodes.MERCHANT_CHANNELMAPPING_READ)
    public Result<List<ChannelMerchantMappingApi.MappingSnapshot>> list(
            @RequestParam(value = "tenant_id", required = false) String tenantId,
            @RequestParam(value = "mch_no", required = false) String mchNo,
            @RequestParam(value = "source_no", required = false) String sourceNo,
            @RequestParam(value = "sp_no", required = false) String spNo) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        List<ChannelMerchantMappingApi.MappingSnapshot> rows;
        if (claims.dataScope() == DataScope.PLATFORM) {
            if (sourceNo != null && !sourceNo.isBlank()) {
                rows = service.listBySource(sourceNo);
            } else if (spNo != null && !spNo.isBlank()) {
                rows = service.listBySp(spNo);
            } else if (tenantId != null && !tenantId.isBlank()
                    && mchNo != null && !mchNo.isBlank()) {
                rows = service.listByMerchant(tenantId, mchNo);
            } else {
                throw new BizException(CommonErrorCode.PARAM_MISSING,
                        "至少提供 source_no / sp_no / (tenant_id + mch_no) 之一");
            }
        } else if (claims.dataScope() == DataScope.SERVICE_PROVIDER) {
            // P-D1：服务商只能看自己名下台账；传入他人 sp_no 按同形 404 处理。
            if (spNo != null && !spNo.isBlank() && !spNo.equals(claims.tenantId())) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
            }
            rows = service.listBySp(claims.tenantId());
        } else {
            // 商户/直连商户只能看自己：tenant_id = mch_no 模型，忽略越权参数并同形返回空。
            if ((tenantId != null && !tenantId.equals(claims.tenantId()))
                    || (mchNo != null && !mchNo.equals(claims.tenantId()))) {
                throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
            }
            rows = service.listByMerchant(claims.tenantId(), claims.tenantId());
        }
        return Result.ok(rows, TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    public record RegisterRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_id") String tenantId,
            @com.fasterxml.jackson.annotation.JsonProperty("mch_no") String mchNo,
            @com.fasterxml.jackson.annotation.JsonProperty("sp_no") String spNo,
            @com.fasterxml.jackson.annotation.JsonProperty("channel_code") String channelCode,
            @com.fasterxml.jackson.annotation.JsonProperty("source_no") String sourceNo,
            @com.fasterxml.jackson.annotation.JsonProperty("channel_merchant_id") String channelMerchantId,
            @com.fasterxml.jackson.annotation.JsonProperty("sub_appid") String subAppid,
            @com.fasterxml.jackson.annotation.JsonProperty("auth_app_id") String authAppId,
            @com.fasterxml.jackson.annotation.JsonProperty("report_status") String reportStatus,
            @com.fasterxml.jackson.annotation.JsonProperty("scenes") Set<String> scenes,
            @com.fasterxml.jackson.annotation.JsonProperty("app_auth_token") String appAuthToken,
            @com.fasterxml.jackson.annotation.JsonProperty("token_re_expires_at") LocalDateTime tokenReExpiresAt) {
    }

    public record StatusRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_id") String tenantId,
            @com.fasterxml.jackson.annotation.JsonProperty("status") String status) {
    }

    public record TenantRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_id") String tenantId) {
    }

    public record TokenRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_id") String tenantId,
            @com.fasterxml.jackson.annotation.JsonProperty("app_auth_token") String appAuthToken,
            @com.fasterxml.jackson.annotation.JsonProperty("app_refresh_token") String appRefreshToken,
            @com.fasterxml.jackson.annotation.JsonProperty("re_expires_at") LocalDateTime reExpiresAt) {
    }

    public record MigrationRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("sp_no") String spNo,
            @com.fasterxml.jackson.annotation.JsonProperty("confirmation_id") Long confirmationId) {
    }
}
