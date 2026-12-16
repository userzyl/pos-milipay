package com.pay.milipay.reverse.controller.merchant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.reverse.service.RefundService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** P-MC-03：tenant 只取令牌；非商户 403。 */
class MerchantRefundControllerTest {

    @AfterEach
    void tearDown() {
        SecurityContext.clear();
    }

    @Test
    void listUsesTokenTenant() {
        RefundService service = mock(RefundService.class);
        when(service.list("t1")).thenReturn(List.of());
        SecurityContext.set(new TokenClaims("acc", "t1", null, List.of("MCH"),
                List.of("mch.refund.read"), DataScope.MERCHANT, "MCH", "INDIRECT",
                0, 9_999_999_999L, 1, "sess", false, false));
        new MerchantRefundController(service).refunds();
        verify(service).list("t1");
    }

    @Test
    void rejectNonMerchantToken() {
        RefundService service = mock(RefundService.class);
        SecurityContext.set(new TokenClaims("acc", "0", null, List.of("ADMIN"),
                List.of(), DataScope.PLATFORM, "MGMT", "INDIRECT", 0, 9_999_999_999L,
                1, "sess", false, false));
        assertThatThrownBy(() -> new MerchantRefundController(service).refunds())
                .isInstanceOf(BizException.class);
    }
}
