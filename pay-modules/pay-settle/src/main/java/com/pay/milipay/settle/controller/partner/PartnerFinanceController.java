package com.pay.milipay.settle.controller.partner;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.settle.controller.dto.InvoiceVo;
import com.pay.milipay.settle.controller.dto.ProfitOrderVo;
import com.pay.milipay.settle.controller.dto.SettleOrderVo;
import com.pay.milipay.settle.service.InvoiceService;
import com.pay.milipay.settle.service.ProfitService;
import com.pay.milipay.settle.service.SettleQueryService;
import com.pay.milipay.settle.service.SettleService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 服务商端分润/结算/发票（P-SP-06/07/08）：tenant 只取令牌。 */
@RestController
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class PartnerFinanceController {

    public record InvoiceApplyRequest(String scope, String period, Long amount, Integer taxRateBp,
                                      String buyerName, String requestNo) {
    }

    private final ProfitService profitService;
    private final SettleQueryService queryService;
    private final SettleService settleService;
    private final InvoiceService invoiceService;

    public PartnerFinanceController(ProfitService profitService, SettleQueryService queryService,
                                    SettleService settleService, InvoiceService invoiceService) {
        this.profitService = profitService;
        this.queryService = queryService;
        this.settleService = settleService;
        this.invoiceService = invoiceService;
    }

    @GetMapping("/v1/partner/profits")
    @RequirePermission(PermissionCodes.SP_PROFIT_READ)
    public Result<List<ProfitOrderVo>> profits() {
        TokenClaims claims = requirePartner();
        return Result.ok(ProfitOrderVo.ofList(profitService.list(claims.tenantId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/partner/profits/detail")
    @RequirePermission(PermissionCodes.SP_PROFIT_DETAIL)
    public Result<ProfitOrderVo> profit(@RequestParam("profit_no") String profitNo) {
        TokenClaims claims = requirePartner();
        return Result.ok(ProfitOrderVo.of(profitService.detail(claims.tenantId(), profitNo)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/partner/settlements")
    @RequirePermission(PermissionCodes.SP_SETTLEMENT_READ)
    public Result<List<SettleOrderVo>> settlements() {
        TokenClaims claims = requirePartner();
        return Result.ok(SettleOrderVo.ofList(queryService.settlements(claims.tenantId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/partner/settlements/detail")
    @RequirePermission(PermissionCodes.SP_SETTLEMENT_DETAIL)
    public Result<SettleOrderVo> settlement(@RequestParam("settle_no") String settleNo) {
        TokenClaims claims = requirePartner();
        return Result.ok(SettleOrderVo.of(settleService.require(claims.tenantId(), settleNo)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/partner/invoices")
    @RequirePermission(PermissionCodes.SP_INVOICE_READ)
    public Result<List<InvoiceVo>> invoices() {
        TokenClaims claims = requirePartner();
        return Result.ok(InvoiceVo.ofList(invoiceService.list(claims.tenantId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/partner/invoices/detail")
    @RequirePermission(PermissionCodes.SP_INVOICE_DETAIL)
    public Result<InvoiceVo> invoice(@RequestParam("invoice_no") String invoiceNo) {
        TokenClaims claims = requirePartner();
        return Result.ok(InvoiceVo.of(invoiceService.detail(claims.tenantId(), invoiceNo)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/partner/invoices")
    @RequirePermission(PermissionCodes.SP_INVOICE_APPLY)
    public Result<InvoiceVo> applyInvoice(@RequestBody InvoiceApplyRequest request) {
        TokenClaims claims = requirePartner();
        if (request == null || request.period() == null || request.period().isBlank()
                || request.amount() == null || request.taxRateBp() == null
                || request.buyerName() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return Result.ok(InvoiceVo.of(invoiceService.apply(claims.tenantId(), request.scope(),
                        request.period(), request.amount(), request.taxRateBp(), request.buyerName(), request.requestNo())),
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
