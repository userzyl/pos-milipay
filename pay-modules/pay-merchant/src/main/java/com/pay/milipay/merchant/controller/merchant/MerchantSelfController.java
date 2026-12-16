package com.pay.milipay.merchant.controller.merchant;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.pay.milipay.common.api.Result;import com.pay.milipay.common.error.BizException;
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
import com.pay.milipay.merchant.service.MerchantAdminService.MchView;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 商户端档案（P-MC-12）：tenant 只取令牌。 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantSelfController {

    private final MerchantAdminService service;
    private final MerchantQueryApi merchantQueryApi;

    /** §6.11.1 通用字段编辑；可选装配。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.pay.milipay.merchant.service.MerchantProfileOpsService profileOpsService;

    public MerchantSelfController(MerchantAdminService service, MerchantQueryApi merchantQueryApi) {
        this.service = service;
        this.merchantQueryApi = merchantQueryApi;
    }

    /** 商户端编辑入参：主体字段仅用于识别"试图直改"，服务端一律拒绝并要求走变更单。 */
    public record ProfileEditRequest(@JsonProperty("mch_name") String mchName,
                                     @JsonProperty("category_code") String categoryCode,
                                     @JsonProperty("contact_name") String contactName,
                                     @JsonProperty("contact_phone") String contactPhone,
                                     @JsonProperty("address") String address,
                                     @JsonProperty("business_hours") String businessHours,
                                     @JsonProperty("remark") String remark) {
    }

    @GetMapping("/v1/mch/profile")
    @RequirePermission(PermissionCodes.MCH_PROFILE_READ)
    public Result<MchView> profile() {
        TokenClaims claims = requireMerchant();
        MerchantQueryApi.MerchantSnapshot mch = currentMerchant(claims.tenantId());
        return Result.ok(service.merchantProfileByTenant(claims.tenantId(), mch.mchNo()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** 通用字段回显（联系人/电话/地址/经营时间/备注）；主体字段仍只读。 */
    @GetMapping("/v1/mch/profile/general")
    @RequirePermission(PermissionCodes.MCH_PROFILE_READ)
    public Result<com.pay.milipay.merchant.service.MerchantProfileOpsService.GeneralProfile> general() {
        TokenClaims claims = requireMerchant();
        MerchantQueryApi.MerchantSnapshot mch = currentMerchant(claims.tenantId());
        if (profileOpsService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "商户档案服务未装配");
        }
        return Result.ok(profileOpsService.general(claims.tenantId(), mch.mchNo()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * §6.11.1 编辑边界：主体信息（商户名称/经营类目）禁止直改，必须走变更单；
     * 允许改联系人/电话/地址/经营时间/备注。与直连侧口径统一（直连同样不能自助改主体）。
     */
    @PostMapping("/v1/mch/profile")
    @RequirePermission(PermissionCodes.MCH_PROFILE_UPDATE)
    public Result<MchView> update(@RequestBody ProfileEditRequest request) {
        TokenClaims claims = requireMerchant();
        MerchantQueryApi.MerchantSnapshot mch = currentMerchant(claims.tenantId());
        MchView current = service.merchantProfileByTenant(claims.tenantId(), mch.mchNo());
        if (request != null && request.mchName() != null && !request.mchName().isBlank()
                && !request.mchName().equals(current.mchName())) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "商户名称属主体信息，不允许直接修改，请走商户变更申请");
        }
        if (request != null && request.categoryCode() != null && !request.categoryCode().isBlank()
                && !request.categoryCode().equals(current.categoryCode())) {
            throw new BizException(CommonErrorCode.NO_PERMISSION,
                    "经营类目属主体信息，不允许直接修改，请走商户变更申请");
        }
        if (profileOpsService == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "商户档案编辑服务未装配");
        }
        profileOpsService.updateGeneral(claims.tenantId(), mch.mchNo(),
                new com.pay.milipay.merchant.service.MerchantProfileOpsService.GeneralUpdate(
                        request == null ? null : request.contactName(),
                        request == null ? null : request.contactPhone(),
                        request == null ? null : request.address(),
                        request == null ? null : request.businessHours(),
                        request == null ? null : request.remark()),
                claims.accountId());
        return Result.ok(service.merchantProfileByTenant(claims.tenantId(), mch.mchNo()),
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
