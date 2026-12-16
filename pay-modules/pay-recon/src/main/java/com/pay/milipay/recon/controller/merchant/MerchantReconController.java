package com.pay.milipay.recon.controller.merchant;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.recon.service.MerchantReconQueryService;
import com.pay.milipay.recon.service.MerchantReconQueryService.BatchView;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import java.nio.charset.StandardCharsets;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 商户端对账（P-MC-05）：只看本租户差异关联批次。 */
@RestController
@ConditionalOnProperty(prefix = "pay.recon", name = "enabled", havingValue = "true")
public class MerchantReconController {

    private final MerchantReconQueryService service;

    public MerchantReconController(MerchantReconQueryService service) {
        this.service = service;
    }

    @GetMapping("/v1/mch/recon/batches")
    @RequirePermission(PermissionCodes.MCH_RECON_READ)
    public Result<List<BatchView>> batches() {
        TokenClaims claims = requireMerchant();
        return Result.ok(service.batches(claims.tenantId()), TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/mch/recon/batches/detail")
    @RequirePermission(PermissionCodes.MCH_RECON_DETAIL)
    public Result<BatchView> detail(@RequestParam("batch_no") String batchNo) {
        TokenClaims claims = requireMerchant();
        return Result.ok(service.batch(claims.tenantId(), batchNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/mch/recon/batches/download")
    @RequirePermission(PermissionCodes.MCH_RECON_DOWNLOAD)
    public ResponseEntity<byte[]> download(@RequestParam("batch_no") String batchNo) {
        TokenClaims claims = requireMerchant();
        byte[] body = service.downloadCsv(claims.tenantId(), batchNo)
                .getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=recon-" + batchNo + ".csv")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(body);
    }

    private TokenClaims requireMerchant() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.MERCHANT
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
