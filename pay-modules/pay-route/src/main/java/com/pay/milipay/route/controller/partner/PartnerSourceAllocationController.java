package com.pay.milipay.route.controller.partner;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.route.controller.dto.PartnerSourceAllocationVo;
import com.pay.milipay.route.service.SourceAllocationService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * P-SP-13 服务商端号源分配视图（需求 §4.10.4、§18.1「号源分配视图（自家）」）。
 *
 * <p>只返回本服务商名下号源与分配额度；成本、凭证、路由规则不出现在响应里。
 * 按 {@code owner_tenant_id = 当前登录租户} 过滤，越权与不存在同形返回空集合。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class PartnerSourceAllocationController {

    private final SourceAllocationService service;

    public PartnerSourceAllocationController(SourceAllocationService service) {
        this.service = service;
    }

    @GetMapping("/v1/partner/source-allocation")
    @RequirePermission(PermissionCodes.SP_SOURCE_READ)
    public Result<List<PartnerSourceAllocationVo>> partnerSources() {
        TokenClaims claims = requirePartner();
        return Result.ok(service.partnerView(claims.tenantId()).stream()
                        .map(PartnerSourceAllocationVo::of).toList(),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePartner() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.SERVICE_PROVIDER
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
