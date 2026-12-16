package com.pay.milipay.channel.controller.admin;

import com.pay.milipay.channel.service.ChannelProviderService;
import com.pay.milipay.channel.service.ChannelProviderService.ProviderView;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * S12 / §9.12：L0 通道商主档平台端点（只读）。
 * 通道商是上游转接合作方主数据，只有平台可读；商户/服务商不可见。
 */
@RestController
@Tag(name = "通道商管理", description = "L0 通道商主档列表与详情（只读）")
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class ChannelProviderController {

    /** 响应 VO（snake_case JSON，与其他管理端一致）。 */
    public record ProviderVo(
            @JsonProperty("provider_no") String providerNo,
            @JsonProperty("provider_name") String providerName,
            @JsonProperty("status") String status,
            @JsonProperty("api_baseline") String apiBaseline,
            @JsonProperty("remark") String remark,
            @JsonProperty("created_at") java.time.LocalDateTime createdAt,
            @JsonProperty("updated_at") java.time.LocalDateTime updatedAt,
            @JsonProperty("created_by") String createdBy,
            @JsonProperty("updated_by") String updatedBy) {

        public static ProviderVo of(ProviderView view) {
            return new ProviderVo(view.providerNo(), view.providerName(), view.status(),
                    view.apiBaseline(), view.remark(), view.createdAt(), view.updatedAt(),
                    view.createdBy(), view.updatedBy());
        }

        public static List<ProviderVo> ofList(List<ProviderView> views) {
            return views == null ? List.of() : views.stream().map(ProviderVo::of).toList();
        }
    }

    private final ChannelProviderService service;

    public ChannelProviderController(ChannelProviderService service) {
        this.service = service;
    }

    @Operation(summary = "通道商列表")
    @GetMapping("/v1/admin/channel-provider/list")
    @RequirePermission(PermissionCodes.CHANNEL_PROVIDER_READ)
    public Result<List<ProviderVo>> providers(
            @RequestParam(name = "status", required = false) String status) {
        requirePlatform();
        return Result.ok(ProviderVo.ofList(service.providers(status)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @Operation(summary = "通道商详情")
    @GetMapping("/v1/admin/channel-provider/detail")
    @RequirePermission(PermissionCodes.CHANNEL_PROVIDER_DETAIL)
    public Result<ProviderVo> provider(@RequestParam("provider_no") String providerNo) {
        requirePlatform();
        if (providerNo == null || providerNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(ProviderVo.of(service.provider(providerNo)),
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
