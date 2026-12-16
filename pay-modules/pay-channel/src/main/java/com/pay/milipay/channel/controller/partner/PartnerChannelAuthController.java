package com.pay.milipay.channel.controller.partner;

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
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 服务商侧渠道授权状态与待重授权提醒（§4.13.3 / §18.1）。
 *
 * <p>只返回本服务商（令牌 sp_no）名下商户的渠道报备/授权台账；
 * 令牌、证书、私钥物理不在响应里（§3.8 / §4.12.2）。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class PartnerChannelAuthController {

    private final ChannelMerchantMappingService mappingService;

    public PartnerChannelAuthController(ChannelMerchantMappingService mappingService) {
        this.mappingService = mappingService;
    }

    @GetMapping("/v1/partner/channel-auth")
    @RequirePermission(PermissionCodes.SP_CHANNELAUTH_READ)
    public Result<List<ChannelMerchantMappingApi.MappingSnapshot>> channelAuth() {
        TokenClaims claims = requireServiceProvider();
        if (claims.spNo() == null || claims.spNo().isBlank()) {
            // 服务商标识缺失按无数据返回，不泄露其他服务商台账
            return Result.ok(List.of(), TraceContext.requestId(), TraceContext.traceId());
        }
        return Result.ok(mappingService.listBySp(claims.spNo()), TraceContext.requestId(),
                TraceContext.traceId());
    }

    private TokenClaims requireServiceProvider() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.SERVICE_PROVIDER
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
