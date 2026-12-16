package com.pay.milipay.channel.controller.partner;

import com.pay.milipay.channel.service.ChannelAdminService;
import com.pay.milipay.channel.service.ChannelAdminService.SourceView;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 服务商端号源（P-SP-03）：只看本租户归属，不返回成本。 */
@RestController
@ConditionalOnProperty(prefix = "pay.channel", name = "enabled", havingValue = "true")
public class PartnerSourceController {

    private final ChannelAdminService service;

    public PartnerSourceController(ChannelAdminService service) {
        this.service = service;
    }

    @GetMapping("/v1/partner/sources")
    @RequirePermission(PermissionCodes.SP_SOURCE_READ)
    public Result<List<SourceView>> sources() {
        TokenClaims claims = requirePartner();
        return Result.ok(service.sourcesByOwner(claims.tenantId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/partner/sources/detail")
    @RequirePermission(PermissionCodes.SP_SOURCE_DETAIL)
    public Result<SourceView> detail(@RequestParam("source_no") String sourceNo) {
        TokenClaims claims = requirePartner();
        return Result.ok(service.sourceForOwner(claims.tenantId(), sourceNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePartner() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.SERVICE_PROVIDER) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
