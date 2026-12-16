package com.pay.milipay.trade.controller.merchant;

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

/** 商户端交易查询（P-MC-02）：tenant 只取令牌。 */
@RestController
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class MerchantTradeController {

    private final TradeOrderService tradeOrderService;
    private final MerchantQueryApi merchantQueryApi;

    public MerchantTradeController(TradeOrderService tradeOrderService,
                                   MerchantQueryApi merchantQueryApi) {
        this.tradeOrderService = tradeOrderService;
        this.merchantQueryApi = merchantQueryApi;
    }

    @GetMapping("/v1/mch/trades")
    @RequirePermission(PermissionCodes.MCH_TRADE_READ)
    public Result<PageResult<TradeOrderVo>> trades(
            @RequestParam(name = "pay_no", required = false) String payNo,
            @RequestParam(name = "out_trade_no", required = false) String outTradeNo,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "statuses", required = false) String statuses,
            @RequestParam(name = "channel_codes", required = false) String channelCodes,
            @RequestParam(name = "scene", required = false) String scene,
            @RequestParam(name = "amount_min", required = false) Long amountMin,
            @RequestParam(name = "amount_max", required = false) Long amountMax,
            @RequestParam(name = "no_suffix", required = false) String noSuffix,
            @RequestParam(name = "time_field", required = false) String timeField,
            @RequestParam(name = "from", required = false)
            @org.springframework.format.annotation.DateTimeFormat(
                    iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME)
            java.time.LocalDateTime from,
            @RequestParam(name = "to", required = false)
            @org.springframework.format.annotation.DateTimeFormat(
                    iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME)
            java.time.LocalDateTime to,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        TokenClaims claims = requireMerchant();
        MerchantQueryApi.MerchantSnapshot mch = currentMerchant(claims.tenantId());
        // 交易列表不接受客户端 mch_no：只按当前商户隔离；§9.9 筛选口径与平台侧一致。
        com.pay.milipay.trade.service.TradeSearchQuery query =
                new com.pay.milipay.trade.service.TradeSearchQuery();
        query.tenantId = claims.tenantId();
        query.mchNo = mch.mchNo();
        query.payNo = payNo;
        query.outTradeNo = outTradeNo;
        query.statuses = csvValues(statuses == null || statuses.isBlank() ? status : statuses);
        query.channelCodes = csvValues(channelCodes);
        query.scene = scene;
        query.amountMin = amountMin;
        query.amountMax = amountMax;
        query.noSuffix = noSuffix;
        query.timeField = timeField;
        query.from = from;
        query.to = to;
        TradeOrderService.SearchResult result = tradeOrderService.search(query, page, pageSize);
        return Result.ok(PageResult.of(
                        result.list().stream().map(TradeOrderVo::of).toList(),
                        result.total(), result.hasMore()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private static java.util.List<String> csvValues(String value) {
        if (value == null || value.isBlank()) {
            return java.util.List.of();
        }
        return java.util.Arrays.stream(value.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    @GetMapping("/v1/mch/trades/detail")
    @RequirePermission(PermissionCodes.MCH_TRADE_DETAIL)
    public Result<TradeOrderVo> detail(@RequestParam("pay_no") String payNo) {
        TokenClaims claims = requireMerchant();
        MerchantQueryApi.MerchantSnapshot mch = currentMerchant(claims.tenantId());
        TradeOrderService.OrderView view = tradeOrderService.query(
                new TradeOrderService.QueryCommand(claims.tenantId(), payNo, null));
        // 同租户下非当前商户的订单同形 404，不泄露存在性。
        if (view == null || !mch.mchNo().equals(view.mchNo())) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return Result.ok(TradeOrderVo.of(view), TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requireMerchant() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.MERCHANT
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    private MerchantQueryApi.MerchantSnapshot currentMerchant(String tenantId) {
        return merchantQueryApi.findPrimaryByTenant(tenantId)
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
    }
}
