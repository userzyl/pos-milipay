package com.pay.milipay.settle.controller.direct;

import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.PermissionCodes;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.trade.PartnerSummaryApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.settle.service.SettleQueryService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 直连端首页（P-DM-01）：只接受 DIRECT_MERCHANT 数据域。 */
@RestController
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class DmHomeController {

    public record HomeVo(String period, long todayAmountFen, long todayCount,
                         long abnormalPending, long pendingSettleFen) {
    }

    private final MerchantQueryApi merchantQueryApi;
    private final PartnerSummaryApi partnerSummaryApi;
    private final SettleQueryService settleQueryService;

    public DmHomeController(MerchantQueryApi merchantQueryApi,
                            PartnerSummaryApi partnerSummaryApi,
                            SettleQueryService settleQueryService) {
        this.merchantQueryApi = merchantQueryApi;
        this.partnerSummaryApi = partnerSummaryApi;
        this.settleQueryService = settleQueryService;
    }

    @GetMapping("/v1/dm/home")
    @RequirePermission(PermissionCodes.DM_HOME_READ)
    public Result<HomeVo> home() {
        TokenClaims claims = requireDirect();
        MerchantQueryApi.MerchantSnapshot mch = merchantQueryApi
                .findPrimaryByTenant(claims.tenantId())
                .filter(m -> "DIRECT".equals(m.entryMode()))
                .orElseThrow(() -> new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        LocalDate today = LocalDate.now();
        LocalDateTime from = today.atStartOfDay();
        LocalDateTime to = today.plusDays(1).atStartOfDay();
        PartnerSummaryApi.TradeSummary trade = partnerSummaryApi.summarize(
                claims.tenantId(), List.of(mch.mchNo()), from, to);
        return Result.ok(new HomeVo(today.toString(), trade.successAmountFen(),
                        trade.successCount(), trade.abnormalPending(),
                        settleQueryService.pendingSettleFen(claims.tenantId())),
                TraceContext.requestId(), TraceContext.traceId());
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
