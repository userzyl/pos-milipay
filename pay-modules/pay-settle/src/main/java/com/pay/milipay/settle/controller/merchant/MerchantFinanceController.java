package com.pay.milipay.settle.controller.merchant;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.export.CsvExport;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.govern.ExportAuditApi;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.settle.controller.dto.InvoiceVo;
import com.pay.milipay.settle.controller.dto.SettleOrderVo;
import com.pay.milipay.settle.service.InvoiceService;
import com.pay.milipay.settle.service.SettleQueryService;
import com.pay.milipay.settle.service.SettleService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 商户端结算/发票（P-MC-04/06）：tenant 只取令牌。 */
@RestController
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class MerchantFinanceController {

    public record InvoiceApplyRequest(String scope, String period, Long amount, Integer taxRateBp,
                                      String buyerName, String requestNo) {
    }

    private final SettleQueryService queryService;
    private final SettleService settleService;
    private final InvoiceService invoiceService;
    private final MerchantQueryApi merchantQueryApi;
    private final List<ExportAuditApi> exportAuditApis;

    public MerchantFinanceController(SettleQueryService queryService, SettleService settleService,
                                     InvoiceService invoiceService, MerchantQueryApi merchantQueryApi,
                                     List<ExportAuditApi> exportAuditApis) {
        this.queryService = queryService;
        this.settleService = settleService;
        this.invoiceService = invoiceService;
        this.merchantQueryApi = merchantQueryApi;
        this.exportAuditApis = exportAuditApis;
    }

    @GetMapping("/v1/mch/settlements")
    @RequirePermission(PermissionCodes.MCH_SETTLEMENT_READ)
    public Result<List<SettleOrderVo>> settlements() {
        TokenClaims claims = requireMerchant();
        currentMerchant(claims.tenantId());
        return Result.ok(SettleOrderVo.ofList(queryService.settlements(claims.tenantId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/mch/settlements/detail")
    @RequirePermission(PermissionCodes.MCH_SETTLEMENT_DETAIL)
    public Result<SettleOrderVo> settlement(@RequestParam("settle_no") String settleNo) {
        TokenClaims claims = requireMerchant();
        currentMerchant(claims.tenantId());
        return Result.ok(SettleOrderVo.of(settleService.require(claims.tenantId(), settleNo)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @Operation(operationId = "mchSettlementDownload")
    @GetMapping("/v1/mch/settlements/{settleNo}/download")
    @RequirePermission(PermissionCodes.MCH_SETTLEMENT_DOWNLOAD)
    public ResponseEntity<byte[]> downloadSettlement(@PathVariable("settleNo") String settleNo,
                                                     HttpServletRequest request) {
        TokenClaims claims = requireMerchant();
        SettleOrderVo po = SettleOrderVo.of(settleService.require(claims.tenantId(), settleNo));
        // B6c-P3-2：与交易导出一致——BOM + 水印首行（租户+操作人）+ 公式注入转义。
        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append(CsvExport.watermark("SETTLE", claims.tenantId(), claims.accountId(),
                LocalDateTime.now())).append('\n');
        csv.append("settle_no,tenant_id,period,cycle,gross,fee,refund_amt,adjust_amt,net,status\n")
                .append(CsvExport.escape(po.settleNo)).append(',')
                .append(CsvExport.escape(po.tenantId)).append(',')
                .append(CsvExport.escape(po.period)).append(',')
                .append(CsvExport.escape(po.cycle)).append(',')
                .append(value(po.gross)).append(',').append(value(po.fee)).append(',')
                .append(value(po.refundAmt)).append(',').append(value(po.adjustAmt)).append(',')
                .append(value(po.net)).append(',').append(CsvExport.escape(po.status)).append('\n');
        // 导出行为留痕（08 §12.5）：下载即一次导出，审计写入失败则拒绝返回文件。
        if (!exportAuditApis.isEmpty()) {
            exportAuditApis.get(0).record(new ExportAuditApi.Entry(settleNo, "SETTLE",
                    claims.tenantId(), claims.accountId(),
                    request == null ? null : request.getRemoteAddr(), 1, null));
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + settleNo + ".csv\"")
                .body(csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private static String value(Long value) {
        return value == null ? "0" : value.toString();
    }

    @GetMapping("/v1/mch/invoices")
    @RequirePermission(PermissionCodes.MCH_INVOICE_READ)
    public Result<List<InvoiceVo>> invoices() {
        TokenClaims claims = requireMerchant();
        currentMerchant(claims.tenantId());
        return Result.ok(InvoiceVo.ofList(invoiceService.list(claims.tenantId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/mch/invoices/detail")
    @RequirePermission(PermissionCodes.MCH_INVOICE_DETAIL)
    public Result<InvoiceVo> invoice(@RequestParam("invoice_no") String invoiceNo) {
        TokenClaims claims = requireMerchant();
        currentMerchant(claims.tenantId());
        return Result.ok(InvoiceVo.of(invoiceService.detail(claims.tenantId(), invoiceNo)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/invoices")
    @RequirePermission(PermissionCodes.MCH_INVOICE_APPLY)
    public Result<InvoiceVo> applyInvoice(@RequestBody InvoiceApplyRequest request) {
        TokenClaims claims = requireMerchant();
        currentMerchant(claims.tenantId());
        if (request == null || request.period() == null || request.period().isBlank()
                || request.amount() == null || request.taxRateBp() == null
                || request.buyerName() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        // 复用 B3b：只允许 BLUE 申请态，幂等键与账期累计额度由 InvoiceService.apply 校验。
        return Result.ok(InvoiceVo.of(invoiceService.apply(claims.tenantId(), request.scope(),
                        request.period(), request.amount(), request.taxRateBp(),
                        request.buyerName(), request.requestNo())),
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

    private MerchantQueryApi.MerchantSnapshot currentMerchant(String tenantId) {
        return merchantQueryApi.findPrimaryByTenant(tenantId)
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
    }
}
