package com.pay.milipay.settle.controller.partner;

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
import com.pay.milipay.settle.service.ProfitService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 服务商首页（P-SP-01）：跨模块只读聚合，tenant/sp 只取令牌。 */
@RestController
@ConditionalOnProperty(prefix = "pay.settle", name = "enabled", havingValue = "true")
public class PartnerHomeController {

    public record HomeVo(String period, long merchantCount, long tradeAmountFen,
                         long tradeCount, long abnormalPending, long profitPendingFen,
                         long profitPendingCount) {
    }

    private final MerchantQueryApi merchantQueryApi;
    private final PartnerSummaryApi partnerSummaryApi;
    private final ProfitService profitService;

    public PartnerHomeController(MerchantQueryApi merchantQueryApi,
                                 PartnerSummaryApi partnerSummaryApi,
                                 ProfitService profitService) {
        this.merchantQueryApi = merchantQueryApi;
        this.partnerSummaryApi = partnerSummaryApi;
        this.profitService = profitService;
    }

    @GetMapping("/v1/partner/home")
    @RequirePermission(PermissionCodes.SP_HOME_READ)
    public Result<HomeVo> home(@RequestParam(name = "period", required = false) String period) {
        TokenClaims claims = requirePartner();
        YearMonth month = parsePeriod(period);
        List<MerchantQueryApi.MerchantSnapshot> merchants =
                merchantQueryApi.listBySp(claims.tenantId(), claims.spNo());
        // AC 字面：商户数保持 ACTIVE；交易/异常按本 SP 全量商户统计，不再筛 ACTIVE。
        long merchantCount = merchants.stream()
                .filter(m -> "ACTIVE".equals(m.status())).count();
        List<String> mchNos = merchants.stream()
                .map(MerchantQueryApi.MerchantSnapshot::mchNo).toList();
        LocalDateTime from = month.atDay(1).atStartOfDay();
        LocalDateTime to = month.plusMonths(1).atDay(1).atStartOfDay();
        PartnerSummaryApi.TradeSummary trade =
                partnerSummaryApi.summarize(claims.tenantId(), mchNos, from, to);
        ProfitService.ProfitSummary profit =
                profitService.summaryBySp(claims.tenantId(), claims.spNo());
        return Result.ok(new HomeVo(month.toString(), merchantCount, trade.successAmountFen(),
                        trade.successCount(), trade.abnormalPending(),
                        profit.pendingAmountFen(), profit.pendingCount()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private YearMonth parsePeriod(String period) {
        if (period == null || period.isBlank()) {
            return YearMonth.from(LocalDate.now());
        }
        try {
            return YearMonth.parse(period);
        } catch (DateTimeParseException e) {
            throw new BizException(CommonErrorCode.PARAM_MISSING, "period 需为 yyyy-MM");
        }
    }

    private TokenClaims requirePartner() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null || claims.dataScope() != DataScope.SERVICE_PROVIDER
                || claims.tenantId() == null || claims.tenantId().isBlank()
                || claims.spNo() == null || claims.spNo().isBlank()) {
            throw new BizException(CommonErrorCode.NO_PERMISSION);
        }
        return claims;
    }
}
