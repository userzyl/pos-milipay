package com.pay.milipay.merchant.controller.partner;

import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.service.MerchantAdminService;
import com.pay.milipay.merchant.service.MerchantAdminService.MchView;
import com.pay.milipay.merchant.service.MerchantQualificationService;
import com.pay.milipay.merchant.service.MerchantQualificationService.QualificationDetail;
import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 服务商侧商户资质台账与到期预警（§6.12 / §18.1）。
 *
 * <p>只返回本服务商名下商户；跨服务商查询返回空集合（不泄露资源是否存在）。
 * 证号只回显掩码尾部，明文永不外泄。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class PartnerQualificationController {

    private final MerchantAdminService merchantService;
    private final MerchantQualificationService qualificationService;

    public PartnerQualificationController(MerchantAdminService merchantService,
                                          MerchantQualificationService qualificationService) {
        this.merchantService = merchantService;
        this.qualificationService = qualificationService;
    }

    @GetMapping("/v1/partner/qualifications")
    @RequirePermission(PermissionCodes.SP_QUALIFICATION_READ)
    public Result<List<QualificationDetail>> list(
            @RequestParam(name = "mch_no", required = false) String mchNo,
            @RequestParam(name = "status", required = false) String status) {
        TokenClaims claims = requireServiceProvider();
        PageResult<MchView> merchants = merchantService.partnerMerchants(claims.tenantId(),
                claims.spNo(), null, null, 1, 200);
        List<String> ownMchNos = new ArrayList<>();
        for (MchView mch : merchants.list()) {
            if (mch.mchNo() == null) {
                continue;
            }
            if (mchNo != null && !mchNo.isBlank() && !mchNo.equals(mch.mchNo())) {
                continue;
            }
            ownMchNos.add(mch.mchNo());
        }
        List<QualificationDetail> rows = new ArrayList<>();
        for (String ownMchNo : ownMchNos) {
            for (QualificationDetail detail : qualificationService.listDetails(
                    claims.tenantId(), ownMchNo)) {
                if (status != null && !status.isBlank()) {
                    if (!status.equalsIgnoreCase(detail.status())) {
                        continue;
                    }
                }
                rows.add(detail);
            }
        }
        return Result.ok(rows, TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requireServiceProvider() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.SERVICE_PROVIDER
                || claims.tenantId() == null || claims.tenantId().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
