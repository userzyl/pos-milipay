package com.pay.milipay.trade.controller.direct;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.trade.controller.dto.TradeOrderVo;
import com.pay.milipay.trade.service.TradeOrderService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 直连端交易（P-DM-02）：tenant 只取令牌。 */
@RestController
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class DmTradeController {

    private final TradeOrderService tradeOrderService;
    private final MerchantQueryApi merchantQueryApi;

    public DmTradeController(TradeOrderService tradeOrderService,
                             MerchantQueryApi merchantQueryApi) {
        this.tradeOrderService = tradeOrderService;
        this.merchantQueryApi = merchantQueryApi;
    }

    @GetMapping("/v1/dm/trades")
    @RequirePermission(PermissionCodes.DM_TRADE_READ)
    public Result<PageResult<TradeOrderVo>> trades(
            @RequestParam(name = "pay_no", required = false) String payNo,
            @RequestParam(name = "out_trade_no", required = false) String outTradeNo,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        TokenClaims claims = requireDirect();
        PageResult<TradeOrderService.OrderView> result = tradeOrderService.page(
                claims.tenantId(), payNo, outTradeNo, null, status, page, pageSize);
        return Result.ok(PageResult.of(result.list().stream().map(TradeOrderVo::of).toList(),
                        result.total(), result.hasMore()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/dm/trades/detail")
    @RequirePermission(PermissionCodes.DM_TRADE_DETAIL)
    public Result<TradeOrderVo> detail(@RequestParam("pay_no") String payNo) {
        TokenClaims claims = requireDirect();
        MerchantQueryApi.MerchantSnapshot mch = merchantQueryApi.findPrimaryByTenant(claims.tenantId())
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        TradeOrderService.OrderView view = tradeOrderService.query(
                new TradeOrderService.QueryCommand(claims.tenantId(), payNo, null));
        if (view == null || !mch.mchNo().equals(view.mchNo())) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return Result.ok(TradeOrderVo.of(view), TraceContext.requestId(), TraceContext.traceId());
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
