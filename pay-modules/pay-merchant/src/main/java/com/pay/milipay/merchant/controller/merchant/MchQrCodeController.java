package com.pay.milipay.merchant.controller.merchant;

import com.fasterxml.jackson.annotation.JsonProperty;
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
import com.pay.milipay.merchant.service.QrCodeService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 商户端收款码（§6.8）：只返回本商户自己的码，不含渠道与号源信息。 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MchQrCodeController {

    private final QrCodeService qrCodeService;
    private final MerchantQueryApi merchantQueryApi;

    public MchQrCodeController(QrCodeService qrCodeService, MerchantQueryApi merchantQueryApi) {
        this.qrCodeService = qrCodeService;
        this.merchantQueryApi = merchantQueryApi;
    }

    public record GenerateRequest(@JsonProperty("store_no") String storeNo,
                                  @JsonProperty("terminal_no") String terminalNo,
                                  @JsonProperty("qr_type") String qrType,
                                  @JsonProperty("amount_mode") String amountMode) {
    }

    public record DisableRequest(@JsonProperty("qr_no") String qrNo) {
    }

    @GetMapping("/v1/mch/qrcodes")
    @RequirePermission(PermissionCodes.MCH_STORE_READ)
    public Result<List<QrCodeService.QrCodeView>> list(
            @RequestParam(name = "store_no", required = false) String storeNo) {
        TokenClaims claims = requireMerchant();
        String mchNo = currentMchNo(claims.tenantId());
        return Result.ok(qrCodeService.list(claims.tenantId(), mchNo, storeNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/qrcodes")
    @RequirePermission(PermissionCodes.MCH_STORE_WRITE)
    public Result<QrCodeService.QrCodeView> generate(@RequestBody GenerateRequest request) {
        TokenClaims claims = requireMerchant();
        String mchNo = currentMchNo(claims.tenantId());
        return Result.ok(qrCodeService.generate(new QrCodeService.GenerateCommand(
                        claims.tenantId(), mchNo, request == null ? null : request.storeNo(),
                        request == null ? null : request.terminalNo(),
                        request == null ? null : request.qrType(),
                        request == null ? null : request.amountMode(), claims.accountId())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/mch/qrcodes/disable")
    @RequirePermission(PermissionCodes.MCH_STORE_WRITE)
    public Result<QrCodeService.QrCodeView> disable(@RequestBody DisableRequest request) {
        TokenClaims claims = requireMerchant();
        if (request == null || request.qrNo() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "qr_no 必填");
        }
        String mchNo = currentMchNo(claims.tenantId());
        return Result.ok(qrCodeService.disable(claims.tenantId(), mchNo, request.qrNo(),
                        claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private String currentMchNo(String tenantId) {
        return merchantQueryApi.findPrimaryByTenant(tenantId)
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND))
                .mchNo();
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
