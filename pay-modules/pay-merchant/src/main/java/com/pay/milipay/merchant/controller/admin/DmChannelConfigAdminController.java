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
import com.pay.milipay.merchant.controller.dto.DmChannelConfigView;
import com.pay.milipay.merchant.service.DmChannelConfigService;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 直连商户渠道接入配置管理端（§7.1 / 需求 7）。
 *
 * <p>一个直连商户可配置多个渠道，各渠道字段由渠道自身决定（微信 V3/V2、支付宝公钥/证书…）。
 * 凭据含密钥：读取与写入分别用 `channel.secret.read` / `channel.secret.write` 单独授权；
 * 密钥只写不读，响应仅返回掩码。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DmChannelConfigAdminController {

    private final DmChannelConfigService service;

    public DmChannelConfigAdminController(DmChannelConfigService service) {
        this.service = service;
    }

    public record SaveRequest(
            @JsonProperty("mch_no") String mchNo,
            @JsonProperty("channel_code") String channelCode,
            @JsonProperty("config_version") String configVersion,
            @JsonProperty("config") Map<String, String> config) {
    }

    @GetMapping("/v1/admin/dm/channel-config")
    @RequirePermission(PermissionCodes.CHANNEL_SECRET_READ)
    public Result<DmChannelConfigView> get(@RequestParam("mch_no") String mchNo) {
        requirePlatform();
        return Result.ok(service.get(mchNo), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/dm/channel-config")
    @RequirePermission(PermissionCodes.CHANNEL_SECRET_WRITE)
    public Result<DmChannelConfigView> save(@RequestBody SaveRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        DmChannelConfigView view = service.save(new DmChannelConfigService.SaveCommand(
                request.mchNo(), request.channelCode(), request.configVersion(),
                request.config(), claims.accountId()));
        return Result.ok(view, TraceContext.requestId(), TraceContext.traceId());
    }

    @DeleteMapping("/v1/admin/dm/channel-config")
    @RequirePermission(PermissionCodes.CHANNEL_SECRET_WRITE)
    public Result<Boolean> delete(@RequestParam("mch_no") String mchNo,
                                  @RequestParam("channel_code") String channelCode) {
        TokenClaims claims = requirePlatform();
        service.delete(mchNo, channelCode, claims.accountId());
        return Result.ok(Boolean.TRUE, TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
