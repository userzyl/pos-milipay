package com.pay.milipay.trade.controller.admin;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.trade.controller.dto.AbnormalOrderVo;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.trade.service.AbnormalPoolService;
import com.pay.milipay.trade.service.TradeOrderService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.pay.milipay.trade.controller.dto.*;

/** 交易异常单管理入口（P2-3 / 04 §6.3）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.trade", name = "enabled", havingValue = "true")
public class TradeAdminController {

    private final AbnormalPoolService abnormalPoolService;
    private final TradeOrderService tradeOrderService;

    public TradeAdminController(AbnormalPoolService abnormalPoolService,
                                TradeOrderService tradeOrderService) {
        this.abnormalPoolService = abnormalPoolService;
        this.tradeOrderService = tradeOrderService;
    }

    @GetMapping("/v1/admin/trade/orders")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.TRADE_ORDER_PAGE)
    public Result<PageResult<TradeOrderVo>> orders(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "pay_no", required = false) String payNo,
            @RequestParam(name = "out_trade_no", required = false) String outTradeNo,
            @RequestParam(name = "mch_no", required = false) String mchNo,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "channel_status", required = false) String channelStatus,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        // S06：channel_status 与 status 为 AND 组合（如 status=PAYING + channel_status=UNKNOWN
        // 查"渠道未知"单）；S10：列表 VO 带 status_display（§11.6 展示映射）。
        return Result.ok(TradeOrderVo.ofPage(tradeOrderService.pageOrders(tenantId, payNo, outTradeNo,
                        mchNo, status, channelStatus, page, pageSize)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/trade/orders/detail")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.TRADE_ORDER_DETAIL)
    public Result<TradeOrderVo> orderDetail(@RequestParam("tenant_id") String tenantId,
                                            @RequestParam("pay_no") String payNo) {
        requirePlatform();
        // S10：详情同样走 TradeOrderVo，带 status_display（含 PAYING+UNKNOWN → "未知"）。
        return Result.ok(TradeOrderVo.of(tradeOrderService.query(
                        new TradeOrderService.QueryCommand(tenantId, payNo, null))),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/trade/orders/close")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.TRADE_ORDER_CLOSE)
    public Result<TradeOrderService.OrderView> closeOrder(@RequestBody CloseOrderRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.payNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(tradeOrderService.close(request.tenantId(), request.payNo()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/trade/abnormals")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.TRADE_ABNORMAL_READ)
    public Result<PageResult<AbnormalOrderVo>> abnormals(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam(name = "pool_type", required = false) String poolType,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        return Result.ok(AbnormalOrderVo.ofPage(abnormalPoolService.page(tenantId, poolType, status, page, pageSize)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/admin/trade/abnormal/close")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.TRADE_ABNORMAL_CLOSE)
    public Result<AbnormalOrderVo> closeAbnormal(@RequestBody CloseAbnormalRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.resolution() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(AbnormalOrderVo.of(abnormalPoolService.close(request.tenantId(), request.payNo(),
                        request.poolType(), request.resolution(), request.reasonCode(),
                        claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 异常池人工处置：解决 STATUS_CONFLICT 等单子只能等 24h 自动关闭的问题（TRD-03）。 */
    @PostMapping("/v1/admin/trade/abnormal/dispose")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.TRADE_ABNORMAL_DISPOSE)
    public Result<AbnormalOrderVo> disposeAbnormal(
            @RequestBody com.pay.milipay.trade.controller.dto.DisposeAbnormalRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.disposition() == null || request.reasonCode() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        AbnormalPoolService.Disposition disposition;
        try {
            disposition = AbnormalPoolService.Disposition.valueOf(request.disposition());
        } catch (IllegalArgumentException e) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "未知处置动作: " + request.disposition());
        }
        return Result.ok(AbnormalOrderVo.of(abnormalPoolService.dispose(request.tenantId(), request.payNo(),
                        request.poolType(), disposition, request.reasonCode(), claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * §9.9 交易记录管理面：统一列表（筛选 + 分页/游标）。时间范围默认近 7 天、上限 92 天。
     */
    @GetMapping("/v1/admin/trade/records")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.TRADE_ORDER_PAGE)
    public Result<TradeOrderService.SearchResult> records(
            @RequestParam("tenant_id") String tenantId,
            @RequestParam(name = "sp_no", required = false) String spNo,
            @RequestParam(name = "mch_no", required = false) String mchNo,
            @RequestParam(name = "app_id", required = false) String appId,
            @RequestParam(name = "channel_codes", required = false) String channelCodes,
            @RequestParam(name = "source_no", required = false) String sourceNo,
            @RequestParam(name = "scene", required = false) String scene,
            @RequestParam(name = "statuses", required = false) String statuses,
            @RequestParam(name = "channel_status", required = false) String channelStatus,
            @RequestParam(name = "amount_min", required = false) Long amountMin,
            @RequestParam(name = "amount_max", required = false) Long amountMax,
            @RequestParam(name = "no", required = false) String anyNo,
            @RequestParam(name = "pay_no", required = false) String payNo,
            @RequestParam(name = "out_trade_no", required = false) String outTradeNo,
            @RequestParam(name = "channel_order_no", required = false) String channelOrderNo,
            @RequestParam(name = "refund_no", required = false) String refundNo,
            @RequestParam(name = "no_suffix", required = false) String noSuffix,
            @RequestParam(name = "payer_tail", required = false) String payerTail,
            @RequestParam(name = "has_refund", required = false) Boolean hasRefund,
            @RequestParam(name = "has_split", required = false) Boolean hasSplit,
            @RequestParam(name = "has_dispute", required = false) Boolean hasDispute,
            @RequestParam(name = "abnormal_pool", required = false) Boolean abnormalPool,
            @RequestParam(name = "retry_over", required = false) Integer retryOver,
            @RequestParam(name = "time_field", required = false) String timeField,
            @RequestParam(name = "from", required = false)
            @org.springframework.format.annotation.DateTimeFormat(
                    iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME)
            java.time.LocalDateTime from,
            @RequestParam(name = "to", required = false)
            @org.springframework.format.annotation.DateTimeFormat(
                    iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME)
            java.time.LocalDateTime to,
            @RequestParam(name = "order_by", required = false) String orderBy,
            @RequestParam(name = "asc", required = false, defaultValue = "false") boolean asc,
            @RequestParam(name = "cursor_time", required = false)
            @org.springframework.format.annotation.DateTimeFormat(
                    iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME)
            java.time.LocalDateTime cursorTime,
            @RequestParam(name = "cursor_id", required = false) Long cursorId,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        com.pay.milipay.trade.service.TradeSearchQuery query =
                new com.pay.milipay.trade.service.TradeSearchQuery();
        query.tenantId = tenantId;
        query.spNo = spNo;
        query.mchNo = mchNo;
        query.appId = appId;
        query.channelCodes = csvValues(channelCodes);
        query.sourceNo = sourceNo;
        query.scene = scene;
        query.statuses = csvValues(statuses);
        query.channelStatus = channelStatus;
        query.amountMin = amountMin;
        query.amountMax = amountMax;
        query.anyNo = anyNo;
        query.payNo = payNo;
        query.outTradeNo = outTradeNo;
        query.channelOrderNo = channelOrderNo;
        query.refundNo = refundNo;
        query.noSuffix = noSuffix;
        query.payerTail = payerTail;
        query.hasRefund = hasRefund;
        query.hasSplit = hasSplit;
        query.hasDispute = hasDispute;
        query.inAbnormalPool = abnormalPool;
        query.retryOver = retryOver;
        query.timeField = timeField;
        query.from = from;
        query.to = to;
        query.orderBy = orderBy;
        query.asc = asc;
        query.cursorTime = cursorTime;
        query.cursorId = cursorId;
        return Result.ok(tradeOrderService.search(query, page, pageSize),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** §11.2 状态不符修正：只改支付单业务状态 + 追加轨迹，不动对账记录。 */
    @PostMapping("/v1/admin/trade/orders/correct-status")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.TRADE_ORDER_DETAIL)
    public Result<TradeOrderVo> correctStatus(@RequestBody java.util.Map<String, Object> request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.get("tenant_id") == null || request.get("pay_no") == null
                || request.get("target_status") == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(TradeOrderVo.of(tradeOrderService.correctStatus(
                        String.valueOf(request.get("tenant_id")),
                        String.valueOf(request.get("pay_no")),
                        String.valueOf(request.get("target_status")),
                        request.get("reason_code") == null ? null : String.valueOf(request.get("reason_code")),
                        request.get("evidence_ref") == null ? null : String.valueOf(request.get("evidence_ref")),
                        claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private static java.util.List<String> csvValues(String value) {
        if (value == null || value.isBlank()) {
            return java.util.List.of();
        }
        return java.util.Arrays.stream(value.split(","))
                .map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
