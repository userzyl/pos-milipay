package com.pay.milipay.merchant.controller.admin;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.api.MerchantRestrictionQueryApi;
import com.pay.milipay.merchant.service.MerchantListQueryService;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 商户列表增强查询与详情一屏聚合（§6.11.2）。
 *
 * <p>旧接口 {@code /v1/admin/mch/page} 保持原样；本组接口补齐派生列/跨表筛选/排序
 * 与详情聚合，前端可平滑切换，不会因字段变更多一处"旧页面解析失败"。</p>
 */
@RestController
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class MerchantInsightAdminController {

    private final MerchantListQueryService listQueryService;
    private final MerchantRestrictionQueryApi restrictionQueryApi;

    public MerchantInsightAdminController(MerchantListQueryService listQueryService,
                                          MerchantRestrictionQueryApi restrictionQueryApi) {
        this.listQueryService = listQueryService;
        this.restrictionQueryApi = restrictionQueryApi;
    }

    @GetMapping("/v1/admin/mch/query")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_PAGE)
    public Result<MerchantListQueryService.Page> query(
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "keyword", required = false) String keyword,
            @RequestParam(name = "sp_no", required = false) String spNo,
            @RequestParam(name = "category_code", required = false) String categoryCode,
            @RequestParam(name = "risk_level", required = false) String riskLevel,
            @RequestParam(name = "kyc_status", required = false) String kycStatus,
            @RequestParam(name = "report_status", required = false) String reportStatus,
            @RequestParam(name = "created_from", required = false) LocalDateTime createdFrom,
            @RequestParam(name = "created_to", required = false) LocalDateTime createdTo,
            @RequestParam(name = "qualification_expiring", required = false) Boolean qualificationExpiring,
            @RequestParam(name = "has_todo", required = false) Boolean hasTodo,
            @RequestParam(name = "sort_by", required = false) String sortBy,
            @RequestParam(name = "ascending", defaultValue = "false") boolean ascending,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "page_size", defaultValue = "20") int pageSize) {
        requirePlatform();
        return Result.ok(listQueryService.page(new MerchantListQueryService.Filter(status,
                        keyword, spNo, categoryCode, riskLevel, kycStatus, reportStatus,
                        createdFrom, createdTo, qualificationExpiring, hasTodo, sortBy,
                        ascending, page, pageSize)),
                TraceContext.requestId(), TraceContext.traceId());
    }

    @GetMapping("/v1/admin/mch/overview")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_DETAIL)
    public Result<MerchantListQueryService.Overview> overview(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam("mch_no") String mchNo,
            @RequestParam(name = "sp_no", required = false) String spNo) {
        requirePlatform();
        return Result.ok(listQueryService.overview(tenantId, mchNo, spNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /** §6.9 风险动作查看：当前未到期的限制新增处置（MERCHANT/SOURCE/APP）。 */
    @GetMapping("/v1/admin/mch/restrictions")
    @RequirePermission(PermissionCodes.MERCHANT_PROFILE_READ)
    public Result<List<MerchantRestrictionQueryApi.Restriction>> restrictions(
            @RequestParam(name = "tenant_id", required = false) String tenantId,
            @RequestParam("mch_no") String mchNo) {
        requirePlatform();
        if (mchNo == null || mchNo.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "mch_no 必填");
        }
        return Result.ok(restrictionQueryApi.activeRestrictions(tenantId, mchNo),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private TokenClaims requirePlatform() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.PLATFORM) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
