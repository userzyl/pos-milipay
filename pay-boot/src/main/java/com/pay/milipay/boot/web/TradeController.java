package com.pay.milipay.boot.web;

import com.pay.milipay.access.web.OpenApiSignatureFilter;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.trade.service.TradeOrderService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 开放交易入口（P2-07）。应用身份由接入层验签后写入请求属性，tenant/mch 不从请求体取。
 */
@RestController
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class TradeController {

    public record UnifiedRequest(String appId, String outTradeNo, String channelCode, String scene,
                                 String subject, Long amount, String notifyUrl) {
    }

    public record CloseRequest(String payNo) {
    }

    private final TradeOrderService tradeOrderService;

    public TradeController(TradeOrderService tradeOrderService) {
        this.tradeOrderService = tradeOrderService;
    }

    @PostMapping("/v1/pay/unified")
    public Result<TradeOrderService.OrderView> unified(@RequestBody UnifiedRequest request,
                                                       HttpServletRequest httpRequest) {
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String appId = attr(httpRequest, OpenApiSignatureFilter.ATTR_APP_ID);
        if (appId.isBlank()) {
            appId = request.appId();
        }
        if (request.amount() == null || request.outTradeNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        TradeOrderService.OrderView view = tradeOrderService.create(new TradeOrderService.CreateCommand(
                appId, request.outTradeNo(), request.channelCode(), request.scene(),
                request.subject(), request.amount(), request.notifyUrl()));
        return Result.ok(view, TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/pay/query")
    public Result<TradeOrderService.OrderView> query(
            @RequestParam(name = "pay_no", required = false) String payNo,
            @RequestParam(name = "out_trade_no", required = false) String outTradeNo,
            HttpServletRequest httpRequest) {
        String tenantId = attr(httpRequest, OpenApiSignatureFilter.ATTR_TENANT_ID);
        if (tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.SIGN_INVALID);
        }
        return Result.ok(tradeOrderService.query(new TradeOrderService.QueryCommand(
                tenantId, payNo, outTradeNo)), TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/pay/close")
    public Result<TradeOrderService.OrderView> close(@RequestBody CloseRequest request,
                                                     HttpServletRequest httpRequest) {
        if (request == null || request.payNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        String tenantId = attr(httpRequest, OpenApiSignatureFilter.ATTR_TENANT_ID);
        if (tenantId.isBlank()) {
            throw new BizException(CommonErrorCode.SIGN_INVALID);
        }
        return Result.ok(tradeOrderService.close(tenantId, request.payNo()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private static String attr(HttpServletRequest request, String name) {
        Object value = request.getAttribute(name);
        return value == null ? "" : value.toString();
    }
}
