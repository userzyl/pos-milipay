package com.pay.milipay.boot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.boot.security.PermissionInterceptor;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.settle.controller.admin.SettleAdminController;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import com.pay.milipay.settle.service.InvoiceService;
import com.pay.milipay.settle.service.LedgerService;
import com.pay.milipay.settle.service.PayoutService;
import com.pay.milipay.settle.service.ProfitService;
import com.pay.milipay.settle.service.SettleQueryService;
import com.pay.milipay.settle.service.SettleService;
import com.pay.milipay.settle.service.SplitService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** P1-7 / N-P1-5 / N3-P0-1：HTTP 复核链路取登录人与服务端角色，不再由请求体自报。 */
class SettleAdminControllerReviewTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<IdentityApi> identityProvider(IdentityApi identity) {
        ObjectProvider<IdentityApi> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(identity);
        return provider;
    }

    @Test
    void http_review_uses_login_identity_and_server_roles() throws Exception {
        PayoutService payout = mock(PayoutService.class);
        PayoutOrderPO reviewed = new PayoutOrderPO();
        reviewed.payoutNo = "PO1";
        reviewed.status = "REVIEWED";
        when(payout.review(any(), any(), any(), any(), any(), any())).thenReturn(reviewed);
        IdentityApi identity = mock(IdentityApi.class);
        when(identity.rolesOf("T0001", "U2")).thenReturn(List.of("FINANCE"));

        SettleAdminController controller = new SettleAdminController(
                mock(SettleQueryService.class), mock(InvoiceService.class),
                mock(ProfitService.class), mock(SplitService.class),
                mock(LedgerService.class), mock(SettleService.class), payout,
                identityProvider(identity),
                mock(org.springframework.beans.factory.ObjectProvider.class));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller)
                .addInterceptors(new PermissionInterceptor(objectMapper, null)).build();
        SecurityContext.set(new TokenClaims("U1", "0", "0", List.of("RISK"),
                List.of("finance.payout.review"), DataScope.PLATFORM, "MGMT", "normal",
                0L, Long.MAX_VALUE, 1, "S1", false, false));

        mvc.perform(post("/v1/admin/settle/payouts/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"T0001\",\"payoutNo\":\"PO1\",\"reviewer2\":\"U2\"}"))
                .andExpect(status().isOk());

        // reviewer1/createdBy 均取登录人 U1；角色 RISK vs FINANCE 由服务端解析。
        verify(payout).review("T0001", "PO1", "U1", "U2", "RISK", "FINANCE");
    }
}
