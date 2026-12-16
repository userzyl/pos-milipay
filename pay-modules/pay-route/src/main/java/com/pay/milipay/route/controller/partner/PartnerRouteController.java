package com.pay.milipay.route.controller.partner;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.route.RouteApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.route.controller.dto.PartnerRouteCandidateVo;
import com.pay.milipay.route.controller.dto.PartnerRouteDecisionVo;
import com.pay.milipay.route.controller.dto.PartnerRouteEliminationVo;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 服务商端路由可见范围（P-SP-04）：只返回自己租户号源的排序结果。
 *
 * <p>B3B-P1-1：不直接返回 {@link RouteApi.RouteDecision}（含成本/权重）；
 * mchNo 必须属于当前服务商；底层号源查询按 owner_tenant_id 过滤；不写决策日志。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.route", name = "enabled", havingValue = "true")
public class PartnerRouteController {

    public record PartnerRouteRequest(String mchNo, String channelCode, String scene,
                                      String categoryCode, Long amountFen, String requestKey) {
    }

    private final RouteApi routeApi;
    private final MerchantQueryApi merchantQueryApi;

    public PartnerRouteController(RouteApi routeApi, MerchantQueryApi merchantQueryApi) {
        this.routeApi = routeApi;
        this.merchantQueryApi = merchantQueryApi;
    }

    @PostMapping("/v1/partner/route-view")
    @RequirePermission(PermissionCodes.SP_ROUTE_VIEW)
    public Result<PartnerRouteDecisionVo> view(@RequestBody PartnerRouteRequest request) {
        TokenClaims claims = requirePartner();
        if (request == null || request.mchNo() == null || request.mchNo().isBlank()
                || request.scene() == null || request.amountFen() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // 商户归属校验：不存在与不属于本服务商同形，避免泄露他人商户存在性。
        MerchantQueryApi.MerchantSnapshot mch = merchantQueryApi.find(claims.tenantId(),
                        request.mchNo())
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        if (mch.spNo() == null || !mch.spNo().equals(claims.spNo())) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        RouteApi.RouteCommand command = new RouteApi.RouteCommand(claims.tenantId(),
                request.mchNo(), request.channelCode(), request.scene(), request.categoryCode(),
                request.amountFen(), request.requestKey());
        return Result.ok(toVo(routeApi.decide(command)), TraceContext.requestId(),
                TraceContext.traceId());
    }

    private PartnerRouteDecisionVo toVo(RouteApi.RouteDecision decision) {
        return new PartnerRouteDecisionVo(decision.ok(), decision.selectedSource(),
                decision.selectedChannelCode(), decision.noRouteReason(),
                decision.candidates() == null ? java.util.List.of() : decision.candidates().stream()
                        .map(c -> new PartnerRouteCandidateVo(c.sourceNo(), c.channelCode()))
                        .toList(),
                decision.eliminated() == null ? java.util.List.of() : decision.eliminated().stream()
                        .map(e -> new PartnerRouteEliminationVo(e.sourceNo(), e.step(), e.reason()))
                        .toList(),
                decision.elapsedMs());
    }

    private TokenClaims requirePartner() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.SERVICE_PROVIDER
                || claims.tenantId() == null || claims.tenantId().isBlank()
                || claims.spNo() == null || claims.spNo().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
