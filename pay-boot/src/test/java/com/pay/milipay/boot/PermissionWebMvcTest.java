package com.pay.milipay.boot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.trade.PartnerSummaryApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.isolation.security.TokenResult;
import com.pay.milipay.isolation.security.TokenVerifier;
import com.pay.milipay.isolation.security.ViewAsStore;
import com.pay.milipay.merchant.controller.direct.DmAppController;
import com.pay.milipay.merchant.controller.direct.DmProfileController;
import com.pay.milipay.merchant.service.AppCredentialService;
import com.pay.milipay.merchant.service.MerchantAdminService;
import com.pay.milipay.merchant.service.MerchantEntityService;
import com.pay.milipay.reverse.controller.direct.DmRefundController;
import com.pay.milipay.reverse.service.RefundService;
import com.pay.milipay.settle.controller.direct.DmFinanceController;
import com.pay.milipay.settle.controller.direct.DmHomeController;
import com.pay.milipay.settle.service.SettleQueryService;
import com.pay.milipay.settle.service.SettleService;
import com.pay.milipay.trade.controller.direct.DmTradeController;
import com.pay.milipay.trade.service.TradeOrderService;
import jakarta.servlet.http.Cookie;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

/** B5R3-P2-2：真实 Spring WebMvc 上下文加载 PermissionWebConfig，覆盖 12 个 DM operation。 */
@WebMvcTest(controllers = {DmHomeController.class, DmTradeController.class, DmFinanceController.class,
        DmAppController.class, DmProfileController.class, DmRefundController.class},
        properties = {"pay.settle.enabled=true", "pay.trade.enabled=true",
                "pay.merchant.enabled=true", "pay.reverse.enabled=true"})
@Import(com.pay.milipay.boot.security.PermissionWebConfig.class)
class PermissionWebMvcTest {

    @Autowired
    private MockMvc mvc;

    @MockBean private MerchantQueryApi merchantQueryApi;
    @MockBean private PartnerSummaryApi partnerSummaryApi;
    @MockBean private SettleQueryService settleQueryService;
    @MockBean private SettleService settleService;
    @MockBean private TradeOrderService tradeOrderService;
    @MockBean private MerchantEntityService merchantEntityService;
    @MockBean private MerchantAdminService merchantAdminService;
    @MockBean private AppCredentialService appCredentialService;
    @MockBean private RefundService refundService;
    @MockBean private TokenVerifier tokenVerifier;
    @MockBean private ViewAsStore viewAsStore;

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    @Test
    void allDmOperationsWithEmptyPermissionsAre403InRealWebMvcContext() throws Exception {
        TokenClaims claims = new TokenClaims("U1", "DMT1", "0", List.of("DM"), List.of(),
                DataScope.DIRECT_MERCHANT, "DM", "DIRECT", 0L, Long.MAX_VALUE, 1,
                "S1", false, false);
        when(tokenVerifier.validate(any())).thenReturn(TokenResult.ok(claims));
        SecurityContext.set(claims);
        // F15 G3：/v1/dm/** 只认 POS_DM_SID，Cookie 名必须与令牌入口一致。
        Cookie cookie = new Cookie("POS_DM_SID", "t");
        String[] gets = {"/v1/dm/home", "/v1/dm/trades", "/v1/dm/trades/detail",
                "/v1/dm/settlements", "/v1/dm/settlements/detail", "/v1/dm/apps", "/v1/dm/profile"};
        for (String path : gets) {
            mvc.perform(get(path).cookie(cookie)).andExpect(status().isForbidden());
        }
        String[] posts = {"/v1/dm/apps", "/v1/dm/apps/rotate", "/v1/dm/profile",
                "/v1/dm/profile/submit", "/v1/dm/refunds"};
        for (String path : posts) {
            mvc.perform(post(path).cookie(cookie).contentType("application/json").content("{}"))
                    .andExpect(status().isForbidden());
        }
    }
}
