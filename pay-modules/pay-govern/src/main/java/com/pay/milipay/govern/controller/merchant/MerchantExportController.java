package com.pay.milipay.govern.controller.merchant;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.govern.ExportDataApi;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.govern.controller.dto.ExportTaskVo;
import com.pay.milipay.govern.service.ExportDispatch;
import com.pay.milipay.govern.service.ExportTaskService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import io.swagger.v3.oas.annotations.Operation;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.nio.file.Path;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 商户端交易导出（P-MC-02）：tenant 只取令牌，复用导出任务与 CSV 治理。 */
@RestController
@ConditionalOnProperty(prefix = "pay.govern", name = "enabled", havingValue = "true")
public class MerchantExportController {

    private final ExportTaskService exportService;
    private final List<ExportDataApi> providers;

    public MerchantExportController(ExportTaskService exportService, List<ExportDataApi> providers) {
        this.exportService = exportService;
        this.providers = providers;
    }

    @Operation(operationId = "mchTradeExportSubmit")
    @PostMapping("/v1/mch/trades/export")
    @RequirePermission(PermissionCodes.MCH_TRADE_EXPORT)
    public Result<ExportTaskVo> exportTrades(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "pay_no", required = false) String payNo) {
        TokenClaims claims = requireMerchant();
        Map<String, Object> filters = new LinkedHashMap<>();
        filters.put("tenantId", claims.tenantId());
        if (status != null) filters.put("status", status);
        if (payNo != null) filters.put("payNo", payNo);
        ExportDataApi provider = providers.stream().filter(p -> p.supports(ExportDataApi.TRADE))
                .findFirst().orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        return Result.ok(ExportTaskVo.of(ExportDispatch.dispatchProbed(exportService,
                ExportDataApi.TRADE, claims.tenantId(), toJson(filters), claims.accountId(), null,
                limit -> provider.rows(ExportDataApi.TRADE, filters, limit))),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @Operation(operationId = "mchExportTaskGet")
    @GetMapping("/v1/mch/export/{exportNo}")
    @RequirePermission(PermissionCodes.MCH_EXPORT_TASK_READ)
    public Result<ExportTaskVo> task(@PathVariable("exportNo") String exportNo) {
        TokenClaims claims = requireMerchant();
        return Result.ok(ExportTaskVo.of(exportService.findForTenant(exportNo, claims.tenantId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @Operation(operationId = "mchExportTaskDownload")
    @GetMapping("/v1/mch/export/{exportNo}/download")
    @RequirePermission(PermissionCodes.MCH_EXPORT_TASK_DOWNLOAD)
    public ResponseEntity<Resource> download(@PathVariable("exportNo") String exportNo) {
        TokenClaims claims = requireMerchant();
        Path file = exportService.requireFileForTenant(exportNo, claims.tenantId());
        String fileName = exportService.fileName(exportNo);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(fileName).build().toString())
                .body(new FileSystemResource(file));
    }

    private String toJson(Object value) {
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(value);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            return "{}";
        }
    }

    private TokenClaims requireMerchant() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.MERCHANT) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
