package com.pay.milipay.settle.controller.partner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.trade.PartnerSummaryApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.settle.service.ProfitService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** P-SP-01 首页：成功聚合、无令牌拒绝、tenant/sp 隔离。 */
class PartnerHomeControllerTest {

    private MerchantQueryApi merchantQueryApi;
    private PartnerSummaryApi partnerSummaryApi;
    private ProfitService profitService;
    private PartnerHomeController controller;

    @BeforeEach
    void setUp() {
        merchantQueryApi = mock(MerchantQueryApi.class);
        partnerSummaryApi = mock(PartnerSummaryApi.class);
        profitService = mock(ProfitService.class);
        controller = new PartnerHomeController(merchantQueryApi, partnerSummaryApi, profitService);
    }

    @AfterEach
    void tearDown() {
        SecurityContext.clear();
    }

    private void partnerToken(String tenantId, String spNo) {
        SecurityContext.set(new TokenClaims("acc", tenantId, spNo, List.of("SP"),
                List.of("sp.home.read"), DataScope.SERVICE_PROVIDER, "PARTNER", "INDIRECT",
                0, 9_999_999_999L, 1, "sess", false, false));
    }

    @Test
    void aggregatesOwnActiveMerchantsAndPeriod() {
        partnerToken("t1", "SP1");
        when(merchantQueryApi.listBySp("t1", "SP1")).thenReturn(List.of(
                new MerchantQueryApi.MerchantSnapshot("M1", "t1", "SP1", "ACTIVE", "INDIRECT", "C1", "L1"),
                new MerchantQueryApi.MerchantSnapshot("M2", "t1", "SP1", "SUSPENDED", "INDIRECT", "C1", "L1")));
        when(partnerSummaryApi.summarize(eq("t1"), eq(List.of("M1", "M2")), any(), any()))
                .thenReturn(new PartnerSummaryApi.TradeSummary(123456, 7, 2));
        when(profitService.summaryBySp("t1", "SP1"))
                .thenReturn(new ProfitService.ProfitSummary(5000, 3));

        PartnerHomeController.HomeVo vo = controller.home("2026-12").data();

        assertThat(vo.merchantCount()).isEqualTo(1);
        assertThat(vo.tradeAmountFen()).isEqualTo(123456);
        assertThat(vo.tradeCount()).isEqualTo(7);
        assertThat(vo.abnormalPending()).isEqualTo(2);
        assertThat(vo.profitPendingFen()).isEqualTo(5000);
        assertThat(vo.profitPendingCount()).isEqualTo(3);
        assertThat(vo.period()).isEqualTo("2026-12");
        // 交易/异常统计使用本 SP 全量商户；只有 merchant_count 筛 ACTIVE。
        verify(partnerSummaryApi).summarize(eq("t1"), eq(List.of("M1", "M2")), any(), any());
        verify(profitService).summaryBySp("t1", "SP1");
    }

    @Test
    void defaultsToCurrentMonthAndEmptyDataReturnsZero() {
        partnerToken("t1", "SP1");
        when(merchantQueryApi.listBySp("t1", "SP1")).thenReturn(List.of());
        when(partnerSummaryApi.summarize(eq("t1"), eq(List.of()), any(), any()))
                .thenReturn(new PartnerSummaryApi.TradeSummary(0, 0, 0));
        when(profitService.summaryBySp("t1", "SP1"))
                .thenReturn(new ProfitService.ProfitSummary(0, 0));

        PartnerHomeController.HomeVo vo = controller.home(null).data();

        assertThat(vo.period()).isEqualTo(java.time.YearMonth.now().toString());
        assertThat(vo.merchantCount()).isZero();
        assertThat(vo.tradeAmountFen()).isZero();
        assertThat(vo.tradeCount()).isZero();
        assertThat(vo.abnormalPending()).isZero();
        assertThat(vo.profitPendingFen()).isZero();
    }

    @Test
    void blankTenantIsRejectedFailClosed() {
        partnerToken(" ", "SP1");
        assertThatThrownBy(() -> controller.home(null)).isInstanceOf(BizException.class);
    }

    @Test
    void rejectNonPartnerToken() {
        SecurityContext.set(new TokenClaims("acc", "0", null, List.of("ADMIN"),
                List.of(), DataScope.PLATFORM, "MGMT", "INDIRECT", 0, 9_999_999_999L,
                1, "sess", false, false));
        assertThatThrownBy(() -> controller.home(null)).isInstanceOf(BizException.class);
    }

    @Test
    void invalidPeriodRejected() {
        partnerToken("t1", "SP1");
        assertThatThrownBy(() -> controller.home("2026-13")).isInstanceOf(BizException.class);
    }
}
