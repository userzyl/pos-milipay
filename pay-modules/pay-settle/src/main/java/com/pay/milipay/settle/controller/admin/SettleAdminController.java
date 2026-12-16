package com.pay.milipay.settle.controller.admin;

import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.settle.controller.dto.SettleOrderVo;
import com.pay.milipay.settle.controller.dto.PayoutOrderVo;
import com.pay.milipay.settle.controller.dto.PayoutReceiptRequest;
import com.pay.milipay.settle.controller.dto.ProfitOrderVo;
import com.pay.milipay.settle.controller.dto.SplitOrderVo;
import com.pay.milipay.settle.controller.dto.ProfitBillVo;
import com.pay.milipay.settle.controller.dto.InvoiceVo;
import com.pay.milipay.settle.controller.dto.AccountBalanceVo;
import com.pay.milipay.settle.controller.dto.AccountFlowVo;
import com.pay.milipay.settle.controller.dto.VoucherVo;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.settle.service.SettleQueryService;
import com.pay.milipay.settle.service.InvoiceService;
import com.pay.milipay.settle.service.ProfitService;
import com.pay.milipay.settle.service.SplitService;
import com.pay.milipay.settle.service.LedgerService;
import com.pay.milipay.settle.service.SettleService;
import com.pay.milipay.settle.service.PayoutService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.pay.milipay.settle.controller.dto.*;

/** 结算域管理查询（P2-10）。 */
@RestController
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class SettleAdminController {

    private final SettleQueryService queryService;
    private final InvoiceService invoiceService;
    private final ProfitService profitService;
    private final SplitService splitService;
    private final LedgerService ledgerService;
    private final SettleService settleService;
    private final PayoutService payoutService;
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.identity.IdentityApi>
            identityApiProvider;
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.recon.AdjustOrderApi>
            adjustOrderApiProvider;

    public SettleAdminController(SettleQueryService queryService, InvoiceService invoiceService,
                                 ProfitService profitService, SplitService splitService,
                                 LedgerService ledgerService, SettleService settleService,
                                 PayoutService payoutService,
                                 org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.identity.IdentityApi>
                                         identityApiProvider,
                                 org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.recon.AdjustOrderApi>
                                         adjustOrderApiProvider) {
        this.queryService = queryService;
        this.invoiceService = invoiceService;
        this.profitService = profitService;
        this.splitService = splitService;
        this.ledgerService = ledgerService;
        this.settleService = settleService;
        this.payoutService = payoutService;
        this.identityApiProvider = identityApiProvider;
        this.adjustOrderApiProvider = adjustOrderApiProvider;
    }

    @PostMapping("/v1/admin/settle/orders/calculate")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_SETTLEMENT_WRITE)
    public Result<SettleOrderVo> calculateSettlement(@RequestBody SettleCalculateRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // FIN-02：金额由 entry 派生，忽略请求体中的 gross/fee/refund/split/penalty。
        // P0-08：按 §10.3 先判结算时点（D1 与 T+1 取较晚者），未到点/对账未完成拒绝出单。
        if (request.period() == null || !request.period().matches("\\d{6}|\\d{8}")) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "账期格式必须为 yyyyMM 或 yyyyMMdd");
        }
        java.time.LocalDate tradeDate = settleService.lastTradeDate(request.tenantId(),
                request.mchNo(), request.period());
        return ok(SettleOrderVo.of(settleService.deriveAndCalculateByTiming(request.tenantId(),
                request.period(), request.cycle(), request.mchNo(), request.channelCode(),
                tradeDate, java.time.LocalDate.now())));
    }

    /** F05：待归属分录清单，供财务认领。 */
    @GetMapping("/v1/admin/settle/unassigned-entries")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_SETTLE_UNASSIGNEDREAD)
    public Result<List<java.util.Map<String, Object>>> unassignedEntries(
            @RequestParam("tenant_id") String tenantId,
            @RequestParam("period") String period) {
        requirePlatform();
        return ok(settleService.unassignedEntries(tenantId, period));
    }

    @PostMapping("/v1/admin/settle/orders/confirm")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_SETTLEMENT_CONFIRM)
    public Result<SettleOrderVo> confirmSettlement(@RequestBody SettleConfirmRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(SettleOrderVo.of(settleService.confirm(request.tenantId(), request.settleNo(), claims.accountId())));
    }

    @PostMapping("/v1/admin/settle/payouts/create")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PAYOUT_CREATE)
    public Result<PayoutOrderVo> createPayout(@RequestBody PayoutCreateRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.amount() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(PayoutOrderVo.of(payoutService.create(request.tenantId(), request.settleNo(), request.amount(),
                request.payeeAccountNo(), claims.accountId(), request.mchNo(), request.accountNo(),
                request.payeeName())));
    }

    @PostMapping("/v1/admin/settle/payouts/review")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PAYOUT_REVIEW)
    public Result<PayoutOrderVo> reviewPayout(@RequestBody PayoutReviewRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.reviewer2() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        com.pay.milipay.contracts.identity.IdentityApi identity = identityApiProvider == null
                ? null : identityApiProvider.getIfAvailable();
        if (identity == null) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "身份服务不可用，禁止复核划付");
        }
        java.util.List<String> reviewer2Roles = identity.rolesOf(request.tenantId(), request.reviewer2());
        String role1 = claims.roles().isEmpty() ? null : claims.roles().get(0);
        String role2 = reviewer2Roles.isEmpty() ? null : reviewer2Roles.get(0);
        return ok(PayoutOrderVo.of(payoutService.review(request.tenantId(), request.payoutNo(),
                claims.accountId(), request.reviewer2(), role1, role2)));
    }

    @PostMapping("/v1/admin/settle/payouts/submit")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PAYOUT_SUBMIT)
    public Result<PayoutOrderVo> submitPayout(@RequestBody PayoutActionRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(PayoutOrderVo.of(payoutService.submit(request.tenantId(), request.payoutNo())));
    }

    @PostMapping("/v1/admin/settle/payouts/failed")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PAYOUT_FAIL)
    public Result<PayoutOrderVo> markPayoutFailed(@RequestBody PayoutActionRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(PayoutOrderVo.of(payoutService.markFailed(request.tenantId(), request.payoutNo(), "CHANNEL_FAILED")));
    }

    @PostMapping("/v1/admin/settle/payouts/paid")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PAYOUT_PAID)
    public Result<PayoutOrderVo> markPayoutPaid(@RequestBody PayoutActionRequest request) {
        requirePlatform();
        if (request == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(PayoutOrderVo.of(payoutService.markPaid(request.tenantId(), request.payoutNo())));
    }

    /** S07：登记划付回单（待核对）。 */
    @PostMapping("/v1/admin/settle/payouts/receipt")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PAYOUT_RECEIPT)
    public Result<Object> recordPayoutReceipt(@RequestBody PayoutReceiptRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.payoutNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(payoutService.recordReceipt(request.tenantId(), request.payoutNo(),
                request.remark()));
    }

    /** S07：回单核对结果。 */
    @PostMapping("/v1/admin/settle/payouts/receipt/match")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PAYOUT_RECEIPT_MATCH)
    public Result<Object> matchPayoutReceipt(@RequestBody PayoutReceiptRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.payoutNo() == null
                || request.matched() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // §10.7：携带七要素时走逐项比对；旧客户端只传 matched 时保持兼容。
        if (request.instructionNo() != null || request.receiptAmount() != null
                || request.institutionSerialNo() != null || request.receiptTime() != null) {
            return ok(payoutService.matchReceipt(request.tenantId(), request.payoutNo(),
                    new PayoutService.ReceiptCheck(request.receiptNo(), request.instructionNo(),
                            request.receiptAmount(), request.payeeName(),
                            request.payeeAccountNo(), request.receiptStatus(),
                            request.institutionSerialNo(), request.receiptTime()),
                    request.remark()));
        }
        return ok(payoutService.matchReceipt(request.tenantId(), request.payoutNo(),
                request.matched(), request.remark()));
    }

    /** S07：退票（复用失败流程，failure_type=RETURNED）。 */
    @PostMapping("/v1/admin/settle/payouts/returned")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PAYOUT_RETURNED)
    public Result<PayoutOrderVo> markPayoutReturned(@RequestBody PayoutActionRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.payoutNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(PayoutOrderVo.of(payoutService.markReturned(request.tenantId(),
                request.payoutNo(), "RETURNED")));
    }

    private static long nz(Long value) {
        return value == null ? 0L : value;
    }

    @PostMapping("/v1/admin/settle/ledger/post")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_ADJUST_CREATE)
    public Result<LedgerService.PostResult> postLedger(@RequestBody LedgerPostRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.tenantId() == null || request.legs() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // FIN-10：手工过账必须挂调账单、原因码与第二复核人，且复核人不得为操作人本人。
        if (request.adjustNo() == null || request.adjustNo().isBlank()
                || request.reasonCode() == null || request.reasonCode().isBlank()
                || request.reviewer() == null || request.reviewer().isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING,
                    "手工过账必须提供调账单号、原因码与复核人");
        }
        if (claims.accountId() != null && claims.accountId().equals(request.reviewer())) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "复核人不得为操作人本人");
        }
        // FIN-10：过账前必须校验调账单已完成双人复核，过账后回写 EXECUTED/凭证号。
        com.pay.milipay.contracts.recon.AdjustOrderApi adjustApi = adjustOrderApiProvider == null
                ? null : adjustOrderApiProvider.getIfAvailable();
        if (adjustApi == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "调账服务不可用，禁止手工过账");
        }
        com.pay.milipay.contracts.recon.AdjustOrderApi.AdjustSnapshot adjust =
                adjustApi.requireReviewed(request.adjustNo());
        if (!request.tenantId().equals(adjust.tenantId())) {
            throw new BizException(CommonErrorCode.NO_PERMISSION, "调账单不属于当前租户");
        }
        java.util.List<LedgerService.Leg> legs = request.legs().stream()
                .map(l -> new LedgerService.Leg(l.accountNo(), l.accountCode(),
                        LedgerService.Direction.valueOf(l.direction()), l.amountFen() == null ? 0 : l.amountFen()))
                .toList();
        // 执行状态回写由 LedgerServiceImpl 在记账同一事务内完成，避免半成功。
        return ok(ledgerService.post(new LedgerService.PostCommand(request.tenantId(),
                "ADJUST", request.adjustNo(), claims.accountId(), java.time.LocalDateTime.now(),
                legs, request.reasonCode(), request.reviewer(), request.mchNo())));
    }

    @GetMapping("/v1/admin/settle/profits")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PROFIT_READ)
    public Result<java.util.List<ProfitOrderVo>> profits(@RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(ProfitOrderVo.ofList(tenantId == null || tenantId.isBlank()
                ? profitService.listAll() : profitService.list(tenantId)));
    }

    @GetMapping("/v1/admin/settle/profits/detail")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PROFIT_DETAIL)
    public Result<ProfitOrderVo> profitDetail(@RequestParam("tenant_id") String tenantId,
                                              @RequestParam("profit_no") String profitNo) {
        requirePlatform();
        return ok(ProfitOrderVo.of(profitService.detail(tenantId, profitNo)));
    }

    @PostMapping("/v1/admin/settle/profits/calculate-chain")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PROFIT_CALC_CHAIN)
    public Result<java.util.List<ProfitOrderVo>> calculateProfitChain(@RequestBody ProfitChainRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.shares() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        java.util.List<ProfitService.ChainShare> shares = request.shares().stream()
                .map(s -> new ProfitService.ChainShare(
                        s.level() == null ? 0 : s.level(),
                        s.rateBp() == null ? 0 : s.rateBp(),
                        s.baseAmountFen() == null ? 0L : s.baseAmountFen()))
                .toList();
        return ok(ProfitOrderVo.ofList(profitService.calculateChain(request.tenantId(),
                request.period(), request.spNo(), shares,
                request.serviceProviderEntitlementFen() == null ? 0L : request.serviceProviderEntitlementFen(),
                request.ruleVersion())));
    }

    @PostMapping("/v1/admin/settle/split")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_SPLIT_CREATE)
    public Result<java.util.List<SplitOrderVo>> createDistribution(@RequestBody SplitApplyRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null || request.payNo() == null || request.shares() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        java.util.List<SplitService.Share> shares = request.shares().stream()
                .map(s -> new SplitService.Share(s.receiverNo(), s.amountFen() == null ? 0 : s.amountFen(), s.ratioBp()))
                .toList();
        return ok(SplitOrderVo.ofList(splitService.apply(request.tenantId(), request.payNo(), request.outSplitNo(), shares)));
    }

    @PostMapping("/v1/admin/settle/profit/confirm")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PROFIT_WRITE)
    public Result<ProfitOrderVo> confirmProfit(@RequestBody ProfitConfirmRequest request) {
        requirePlatform();
        if (request == null) throw new BizException(CommonErrorCode.PARAM_MISSING);
        return ok(ProfitOrderVo.of(profitService.confirm(request.tenantId(), request.profitNo(), "ADMIN")));
    }

    @PostMapping("/v1/admin/settle/profit/bill")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PROFIT_BILL)
    public Result<ProfitBillVo> profitBill(@RequestBody ProfitBillRequest request) {
        requirePlatform();
        if (request == null) throw new BizException(CommonErrorCode.PARAM_MISSING);
        return ok(ProfitBillVo.of(profitService.createBill(request.tenantId(), request.profitNo(), request.payChannel())));
    }

    public record LegacyBalanceReassignRequest(String tenantId, String billNo, String payChannel,
            Long confirmationId, String approvalNo) {
    }

    public record LegacyBalanceVoidRequest(String tenantId, String billNo, Long confirmationId,
            String approvalNo) {
    }

    /** F10：存量"转余额"账单清单（冻结待处理）。 */
    @GetMapping("/v1/admin/settle/profit/bill/legacy-balance")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PROFITBILL_LEGACYREAD)
    public Result<List<ProfitBillVo>> legacyBalance() {
        requirePlatform();
        return ok(ProfitBillVo.ofList(profitService.listLegacyBalance()));
    }

    /** F10：存量 BALANCE 改派为 BANK/OFFSET（双人确认后）。 */
    @PostMapping("/v1/admin/settle/profit/bill/legacy-balance/reassign")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PROFITBILL_LEGACYREASSIGN)
    public Result<ProfitBillVo> legacyBalanceReassign(@RequestBody LegacyBalanceReassignRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) throw new BizException(CommonErrorCode.PARAM_MISSING);
        return ok(ProfitBillVo.of(profitService.reassignLegacyBalance(request.tenantId(),
                request.billNo(), request.payChannel(), request.confirmationId(),
                claims.accountId(), request.approvalNo())));
    }

    /** F10：无法确认的存量 BALANCE 作废。 */
    @PostMapping("/v1/admin/settle/profit/bill/legacy-balance/void")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PROFITBILL_LEGACYVOID)
    public Result<ProfitBillVo> legacyBalanceVoid(@RequestBody LegacyBalanceVoidRequest request) {
        TokenClaims claims = requirePlatform();
        if (request == null) throw new BizException(CommonErrorCode.PARAM_MISSING);
        return ok(ProfitBillVo.of(profitService.voidLegacyBalance(request.tenantId(),
                request.billNo(), request.confirmationId(), claims.accountId(), request.approvalNo())));
    }

    @GetMapping("/v1/admin/settle/invoices")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_INVOICE_READ)
    public Result<List<InvoiceVo>> invoices(@RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(InvoiceVo.ofList(tenantId == null || tenantId.isBlank()
                ? invoiceService.listAll() : invoiceService.list(tenantId)));
    }

    @PostMapping("/v1/admin/settle/invoice")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_INVOICE_WRITE)
    public Result<InvoiceVo> issueInvoice(@RequestBody IssueInvoiceRequest request) {
        requirePlatform();
        if (request == null || request.tenantId() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // B3B-P2-2：蓝票先申请后审核开具；红票沿用原票校验直接开具。
        if (request.invoiceNo() != null && !request.invoiceNo().isBlank()) {
            return ok(InvoiceVo.of(invoiceService.issueApplied(request.tenantId(), request.invoiceNo())));
        }
        if (request.amount() == null || request.taxRateBp() == null
                || request.invoiceType() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        if ("BLUE".equals(request.invoiceType())) {
            throw new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "蓝票须先由服务商申请");
        }
        return ok(InvoiceVo.of(invoiceService.issue(request.tenantId(), request.invoiceType(),
                request.originInvoiceNo(), request.scope(), request.period(), request.amount(),
                request.taxRateBp(), request.buyerName())));
    }

    /** §11.5 发票审核：通过/驳回，审核态不可改金额。 */
    @PostMapping("/v1/admin/settle/invoice/review")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_INVOICE_WRITE)
    public Result<InvoiceVo> reviewInvoice(@RequestBody java.util.Map<String, Object> request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.get("tenant_id") == null
                || request.get("invoice_no") == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        boolean approved = Boolean.parseBoolean(String.valueOf(request.get("approved")));
        return ok(InvoiceVo.of(invoiceService.review(String.valueOf(request.get("tenant_id")),
                String.valueOf(request.get("invoice_no")), approved,
                request.get("remark") == null ? null : String.valueOf(request.get("remark")),
                claims.accountId())));
    }

    /** §11.5 发票作废：仅限未交付且当月。 */
    @PostMapping("/v1/admin/settle/invoice/void")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_INVOICE_WRITE)
    public Result<InvoiceVo> voidInvoice(@RequestBody java.util.Map<String, Object> request) {
        TokenClaims claims = requirePlatform();
        if (request == null || request.get("tenant_id") == null
                || request.get("invoice_no") == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(InvoiceVo.of(invoiceService.voidInvoice(String.valueOf(request.get("tenant_id")),
                String.valueOf(request.get("invoice_no")),
                request.get("reason") == null ? null : String.valueOf(request.get("reason")),
                claims.accountId())));
    }

    /** §11.5 价税巡检四项；返回失败项数。 */
    @PostMapping("/v1/admin/settle/invoices/inspect")
    @com.pay.milipay.contracts.identity.RequirePermission(
            com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_INVOICE_WRITE)
    public Result<Integer> inspectInvoices(@RequestBody java.util.Map<String, Object> request) {
        requirePlatform();
        if (request == null || request.get("tenant_id") == null
                || request.get("period") == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        return ok(invoiceService.inspectPeriod(String.valueOf(request.get("tenant_id")),
                String.valueOf(request.get("period"))));
    }

    @GetMapping("/v1/admin/settle/balances")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_SETTLEMENT_BALANCE_READ)
    public Result<List<AccountBalanceVo>> balances(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(AccountBalanceVo.ofList(queryService.balances(tenantId)));
    }

    @GetMapping("/v1/admin/settle/flows")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_SETTLEMENT_FLOW_READ)
    public Result<List<AccountFlowVo>> flows(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(AccountFlowVo.ofList(queryService.flows(tenantId)));
    }

    @GetMapping("/v1/admin/settle/vouchers")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_SETTLEMENT_VOUCHER_READ)
    public Result<List<VoucherVo>> vouchers(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(VoucherVo.ofList(queryService.vouchers(tenantId)));
    }

    @GetMapping("/v1/admin/settle/orders")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_SETTLEMENT_READ)
    public Result<List<SettleOrderVo>> settlements(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(SettleOrderVo.ofList(tenantId == null || tenantId.isBlank()
                ? queryService.settlementsAll() : queryService.settlements(tenantId)));
    }

    @GetMapping("/v1/admin/settle/orders/detail")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_SETTLEMENT_DETAIL)
    public Result<SettleOrderVo> settlementDetail(@RequestParam("tenant_id") String tenantId,
                                                  @RequestParam("settle_no") String settleNo) {
        requirePlatform();
        return ok(SettleOrderVo.of(settleService.require(tenantId, settleNo)));
    }

    @GetMapping("/v1/admin/settle/payouts")
    @com.pay.milipay.contracts.identity.RequirePermission(com.pay.milipay.contracts.identity.PermissionCodes.FINANCE_PAYOUT_READ)
    public Result<List<PayoutOrderVo>> payouts(
            @RequestParam(name = "tenant_id", required = false) String tenantId) {
        requirePlatform();
        return ok(PayoutOrderVo.ofList(queryService.payouts(tenantId)));
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }

    private <T> Result<T> ok(T data) {
        return Result.ok(data, TraceContext.requestId(), TraceContext.traceId());
    }
}
