package com.pay.milipay.merchant.controller.direct;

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
import com.pay.milipay.merchant.service.MerchantAdminService;
import com.pay.milipay.merchant.service.MerchantAdminService.MchProfileUpdate;
import com.pay.milipay.merchant.service.MerchantAdminService.MchChangeView;
import com.pay.milipay.merchant.service.MerchantAdminService.MchView;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 直连端档案（P-DM-05）：只允许 DIRECT 商户。 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class DmProfileController {

    private final MerchantAdminService service;
    private final MerchantQueryApi merchantQueryApi;

    public DmProfileController(MerchantAdminService service, MerchantQueryApi merchantQueryApi) {
        this.service = service;
        this.merchantQueryApi = merchantQueryApi;
    }

    @GetMapping("/v1/dm/profile")
    @RequirePermission(PermissionCodes.DM_PROFILE_READ)
    public Result<MchView> profile() {
        return Result.ok(requireDirectProfile(), TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * S04（§7.1.3 / §6.6）：直连商户自助改"主体名称"不再原地生效——改走
     * SUBJECT 变更单（商户名变更须平台审批后生效）。变更单由
     * submitMerchantProfile 幂等创建（已有 PENDING SUBJECT 单直接复用）；
     * 经营类目仍允许直接编辑（非主体信息）。
     */
    @PostMapping("/v1/dm/profile")
    @RequirePermission(PermissionCodes.DM_PROFILE_UPDATE)
    public Result<MchView> update(@RequestBody MchProfileUpdate update) {
        TokenClaims claims = requireDirect();
        MchView current = requireDirectProfile();
        if (update != null && update.mchName() != null && !update.mchName().isBlank()
                && !update.mchName().equals(current.mchName())) {
            // 名称变更 → SUBJECT 变更单（不改即刻生效字段，审批通过后生效）
            service.submitMerchantProfile(claims.tenantId(), current.mchNo(),
                    claims.accountId());
        }
        return Result.ok(service.updateMerchantProfile(claims.tenantId(), current.mchNo(),
                        new MchProfileUpdate(null, update == null ? null : update.categoryCode())),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @PostMapping("/v1/dm/profile/submit")
    @RequirePermission(PermissionCodes.DM_PROFILE_SUBMIT)
    public Result<MchChangeView> submit() {
        TokenClaims claims = requireDirect();
        MchView current = requireDirectProfile();
        return Result.ok(service.submitMerchantProfile(claims.tenantId(), current.mchNo(),
                        claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private MchView requireDirectProfile() {
        TokenClaims claims = requireDirect();
        MerchantQueryApi.MerchantSnapshot snapshot = merchantQueryApi
                .findPrimaryByTenant(claims.tenantId())
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        MchView view = service.merchantProfileByTenant(claims.tenantId(), snapshot.mchNo());
        if (!"DIRECT".equals(view.entryMode())) {
            throw new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return view;
    }

    private TokenClaims requireDirect() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.DIRECT_MERCHANT
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
