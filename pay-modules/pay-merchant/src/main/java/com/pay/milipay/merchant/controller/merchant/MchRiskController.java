package com.pay.milipay.merchant.controller.merchant;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.merchant.MerchantRestrictionQueryApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商户端风险处置查看（§6.9 / §18.1）。
 *
 * <p>只读本商户未到期的限制新增/冻结类处置记录；商户号与租户只取令牌。
 * 停用/限制期间记录仍可查（§9.9.7 永不停）。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MchRiskController {

    private final MerchantQueryApi merchantQueryApi;

    @Autowired(required = false)
    private MerchantRestrictionQueryApi restrictionQueryApi;

    public MchRiskController(MerchantQueryApi merchantQueryApi) {
        this.merchantQueryApi = merchantQueryApi;
    }

    @GetMapping("/v1/mch/risk/dispositions")
    @RequirePermission(PermissionCodes.MCH_RISK_READ)
    public Result<List<MerchantRestrictionQueryApi.Restriction>> dispositions() {
        TokenClaims claims = requireMerchant();
        MerchantQueryApi.MerchantSnapshot mch = merchantQueryApi
                .findPrimaryByTenant(claims.tenantId())
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        if (restrictionQueryApi == null) {
            return Result.ok(List.of(), TraceContext.requestId(), TraceContext.traceId());
        }
        return Result.ok(restrictionQueryApi.activeRestrictions(claims.tenantId(), mch.mchNo()),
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
