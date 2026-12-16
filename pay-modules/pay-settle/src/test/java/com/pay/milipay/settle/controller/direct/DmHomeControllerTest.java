package com.pay.milipay.settle.controller.direct;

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
import com.pay.milipay.settle.service.SettleQueryService;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** P-DM-01：直连首页聚合与数据域拒绝。 */
class DmHomeControllerTest {

    @AfterEach
    void tearDown() {
        SecurityContext.clear();
    }

    private TokenClaims token(DataScope scope) {
        return new TokenClaims("acc", "t1", null, List.of("DM"), List.of("dm.home.read"),
                scope, "DM", "DIRECT", 0, 9_999_999_999L, 1, "sess", false, false);
    }

    @Test
    void aggregatesDirectMerchantOnly() {
        MerchantQueryApi merchant = mock(MerchantQueryApi.class);
        PartnerSummaryApi summary = mock(PartnerSummaryApi.class);
        SettleQueryService settle = mock(SettleQueryService.class);
        when(merchant.findPrimaryByTenant("t1")).thenReturn(Optional.of(
                new MerchantQueryApi.MerchantSnapshot("M1", "t1", "0", "ACTIVE", "DIRECT", "C1", "L1")));
        when(summary.summarize(eq("t1"), eq(List.of("M1")), any(), any()))
                .thenReturn(new PartnerSummaryApi.TradeSummary(800, 2, 0));
        when(settle.pendingSettleFen("t1")).thenReturn(300L);
        SecurityContext.set(token(DataScope.DIRECT_MERCHANT));

        DmHomeController.HomeVo vo = new DmHomeController(merchant, summary, settle).home().data();

        assertThat(vo.todayAmountFen()).isEqualTo(800);
        assertThat(vo.todayCount()).isEqualTo(2);
        assertThat(vo.pendingSettleFen()).isEqualTo(300);
    }

    @Test
    void rejectMerchantScope() {
        DmHomeController controller = new DmHomeController(mock(MerchantQueryApi.class),
                mock(PartnerSummaryApi.class), mock(SettleQueryService.class));
        SecurityContext.set(token(DataScope.MERCHANT));
        assertThatThrownBy(controller::home).isInstanceOf(BizException.class);
    }
}
