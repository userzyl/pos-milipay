package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.settle.entity.AccountBalancePO;
import com.pay.milipay.settle.entity.AccountFlowPO;
import com.pay.milipay.settle.entity.PayoutOrderPO;
import com.pay.milipay.settle.entity.SettleOrderPO;
import com.pay.milipay.settle.entity.VoucherPO;
import com.pay.milipay.settle.service.SettleQueryService;
import com.pay.milipay.settle.service.InvoiceService;
import com.pay.milipay.settle.entity.InvoicePO;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 结算域管理查询（P2-10）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SettleAdminController {

    private final SettleQueryService queryService;
    private final InvoiceService invoiceService;

    public SettleAdminController(SettleQueryService queryService, InvoiceService invoiceService) {
        this.queryService = queryService;
        this.invoiceService = invoiceService;
    }

    public record IssueInvoiceRequest(String tenantId, String invoiceType, String originInvoiceNo,
                                      String scope, Long amount, Integer taxRateBp, String buyerName) {
    }

    @GetMapping("/v1/admin/settle/invoices")
    public Result<List<InvoicePO>> invoices(@RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(invoiceService.list(tenantId));
    }

    @PostMapping("/v1/admin/settle/invoice")
    public Result<InvoicePO> issueInvoice(@RequestBody IssueInvoiceRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.amount() == null
                || request.taxRateBp() == null || request.invoiceType() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(invoiceService.issue(request.tenantId(), request.invoiceType(),
                request.originInvoiceNo(), request.scope(), request.amount(), request.taxRateBp(),
                request.buyerName()));
    }

    @GetMapping("/v1/admin/settle/balances")
    public Result<List<AccountBalancePO>> balances(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(queryService.balances(tenantId));
    }

    @GetMapping("/v1/admin/settle/flows")
    public Result<List<AccountFlowPO>> flows(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(queryService.flows(tenantId));
    }

    @GetMapping("/v1/admin/settle/vouchers")
    public Result<List<VoucherPO>> vouchers(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(queryService.vouchers(tenantId));
    }

    @GetMapping("/v1/admin/settle/orders")
    public Result<List<SettleOrderPO>> settlements(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(queryService.settlements(tenantId));
    }

    @GetMapping("/v1/admin/settle/payouts")
    public Result<List<PayoutOrderPO>> payouts(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(queryService.payouts(tenantId));
    }

    private void requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
    }

    private <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
}
