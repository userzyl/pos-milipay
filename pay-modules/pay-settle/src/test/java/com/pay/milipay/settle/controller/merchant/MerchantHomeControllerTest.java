package com.pay.milipay.settle.controller.merchant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.trade.PartnerSummaryApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.service.SettleQueryService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** P-MC-01：商户首页聚合与 403。 */
class MerchantHomeControllerTest {

    private MerchantQueryApi merchantQueryApi;
    private PartnerSummaryApi partnerSummaryApi;
    private SettleQueryService settleQueryService;
    private MerchantHomeController controller;

    @BeforeEach
    void setUp() {
        merchantQueryApi = mock(MerchantQueryApi.class);
        partnerSummaryApi = mock(PartnerSummaryApi.class);
        settleQueryService = mock(SettleQueryService.class);
        controller = new MerchantHomeController(merchantQueryApi, partnerSummaryApi, settleQueryService);
    }

    @AfterEach
    void tearDown() {
        SecurityContext.clear();
    }

    private void merchantToken() {
        SecurityContext.set(new TokenClaims("acc", "t1", null, List.of("MCH"),
                List.of("mch.home.read"), DataScope.MERCHANT, "MCH", "INDIRECT",
                0, 9_999_999_999L, 1, "sess", false, false));
    }

    @Test
    void aggregatesTodayAndPendingSettlement() {
        merchantToken();
        when(merchantQueryApi.findPrimaryByTenant("t1")).thenReturn(Optional.of(
                new MerchantQueryApi.MerchantSnapshot("M1", "t1", "0", "ACTIVE", "DIRECT", "C1", "L1")));
        when(partnerSummaryApi.summarize(eq("t1"), eq(List.of("M1")), any(), any()))
                .thenReturn(new PartnerSummaryApi.TradeSummary(1000, 2, 1));
        when(settleQueryService.pendingSettleFen("t1")).thenReturn(500L);

        MerchantHomeController.HomeVo vo = controller.home().data();

        assertThat(vo.todayAmountFen()).isEqualTo(1000);
        assertThat(vo.todayCount()).isEqualTo(2);
        assertThat(vo.abnormalPending()).isEqualTo(1);
        assertThat(vo.pendingSettleFen()).isEqualTo(500);
    }

    @Test
    void rejectNonMerchantToken() {
        SecurityContext.set(new TokenClaims("acc", "0", null, List.of("ADMIN"),
                List.of(), DataScope.PLATFORM, "MGMT", "INDIRECT", 0, 9_999_999_999L,
                1, "sess", false, false));
        assertThatThrownBy(() -> controller.home()).isInstanceOf(BizException.class);
    }
}
