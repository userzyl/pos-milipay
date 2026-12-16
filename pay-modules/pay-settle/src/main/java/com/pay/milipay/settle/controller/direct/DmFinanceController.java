package com.pay.milipay.settle.controller.direct;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.settle.controller.dto.SettleOrderVo;
import com.pay.milipay.settle.service.SettleQueryService;
import com.pay.milipay.settle.service.SettleService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 直连端结算（P-DM-03）：tenant 只取令牌。 */
@RestController
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class DmFinanceController {

    private final SettleQueryService queryService;
    private final SettleService settleService;

    public DmFinanceController(SettleQueryService queryService, SettleService settleService) {
        this.queryService = queryService;
        this.settleService = settleService;
    }

    @GetMapping("/v1/dm/settlements")
    @RequirePermission(PermissionCodes.DM_SETTLEMENT_READ)
    public Result<List<SettleOrderVo>> settlements() {
        TokenClaims claims = requireDirect();
        return Result.ok(SettleOrderVo.ofList(queryService.settlements(claims.tenantId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/dm/settlements/detail")
    @RequirePermission(PermissionCodes.DM_SETTLEMENT_DETAIL)
    public Result<SettleOrderVo> settlement(@RequestParam("settle_no") String settleNo) {
        TokenClaims claims = requireDirect();
        return Result.ok(SettleOrderVo.of(settleService.require(claims.tenantId(), settleNo)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requireDirect() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.DIRECT_MERCHANT
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
