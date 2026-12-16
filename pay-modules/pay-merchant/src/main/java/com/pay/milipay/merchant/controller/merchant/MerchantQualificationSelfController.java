package com.pay.milipay.merchant.controller.merchant;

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
import com.pay.milipay.merchant.service.MerchantQualificationService;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商户端资质台账（P-MC-14，§6.12）：**只读自家**。
 *
 * <p>服务端权限复用商户档案读码（mch.qualification.read 尚未在身份域登记，
 * 见交付说明"跨模块待配合"）；数据域取令牌租户，不接受请求体里的 tenant_id。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantQualificationSelfController {

    private final MerchantQualificationService qualificationService;
    private final MerchantQueryApi merchantQueryApi;

    public MerchantQualificationSelfController(MerchantQualificationService qualificationService,
                                               MerchantQueryApi merchantQueryApi) {
        this.qualificationService = qualificationService;
        this.merchantQueryApi = merchantQueryApi;
    }

    @GetMapping("/v1/mch/qualifications")
    @RequirePermission(PermissionCodes.MCH_PROFILE_READ)
    public Result<List<MerchantQualificationService.QualificationDetail>> list(
            @RequestParam(name = "status", required = false) String status) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.MERCHANT
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        MerchantQueryApi.MerchantSnapshot snapshot = merchantQueryApi
                .findPrimaryByTenant(claims.tenantId())
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        List<MerchantQualificationService.QualificationDetail> rows =
                qualificationService.listDetails(claims.tenantId(), snapshot.mchNo());
        if (status == null || status.isBlank()) {
            return Result.ok(rows, TraceContext.requestId(), TraceContext.traceId());
        }
        String expected = status.trim().toUpperCase(java.util.Locale.ROOT);
        return Result.ok(rows.stream()
                        .filter(row -> row.status() != null && row.status().equalsIgnoreCase(expected))
                        .toList(),
                TraceContext.requestId(), TraceContext.traceId());
    }
}
