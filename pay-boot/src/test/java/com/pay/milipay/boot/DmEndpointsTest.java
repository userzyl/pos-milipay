package com.pay.milipay.boot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.boot.security.PermissionInterceptor;
import com.pay.milipay.boot.web.GlobalExceptionHandler;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.trade.PartnerSummaryApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.controller.direct.DmAppController;
import com.pay.milipay.merchant.controller.direct.DmProfileController;
import com.pay.milipay.merchant.service.AppCredentialService;
import com.pay.milipay.merchant.service.MerchantAdminService;
import com.pay.milipay.merchant.service.MerchantEntityService;
import com.pay.milipay.reverse.controller.direct.DmRefundController;
import com.pay.milipay.reverse.service.RefundService;
import com.pay.milipay.settle.controller.direct.DmFinanceController;
import com.pay.milipay.settle.controller.direct.DmHomeController;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.service.SettleQueryService;
import com.pay.milipay.settle.service.SettleService;
import com.pay.milipay.trade.controller.direct.DmTradeController;
import com.pay.milipay.trade.service.TradeOrderService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** B5 P2-3：10 个 DM operation 成功路径。 */
class DmEndpointsTest {

    private MerchantQueryApi merchantQueryApi;
    private PartnerSummaryApi partnerSummaryApi;
    private SettleQueryService queryService;
    private SettleService settleService;
    private TradeOrderService tradeService;
    private MerchantEntityService entityService;
    private MerchantAdminService adminService;
    private AppCredentialService credentialService;
    private RefundService refundService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        merchantQueryApi = mock(MerchantQueryApi.class);
        partnerSummaryApi = mock(PartnerSummaryApi.class);
        queryService = mock(SettleQueryService.class);
        settleService = mock(SettleService.class);
        tradeService = mock(TradeOrderService.class);
        entityService = mock(MerchantEntityService.class);
        adminService = mock(MerchantAdminService.class);
        credentialService = mock(AppCredentialService.class);
        refundService = mock(RefundService.class);
        mvc = MockMvcBuilders.standaloneSetup(
                        new DmHomeController(merchantQueryApi, partnerSummaryApi, queryService),
                        new DmTradeController(tradeService, merchantQueryApi),
                        new DmFinanceController(queryService, settleService),
                        new DmAppController(entityService, adminService, merchantQueryApi, credentialService),
                        new DmProfileController(adminService, merchantQueryApi),
                        new DmRefundController(refundService))
                .addInterceptors(new PermissionInterceptor(new ObjectMapper(), null))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        when(merchantQueryApi.findPrimaryByTenant("DMT1")).thenReturn(Optional.of(
                new MerchantQueryApi.MerchantSnapshot("M1", "DMT1", "0", "ACTIVE", "DIRECT", "C1", "L1")));
    }

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    @Test
    void tenDmOperationsSucceed() throws Exception {
        SecurityContext.set(claims(List.of("dm.home.read", "dm.trade.read", "dm.trade.detail",
                "dm.settlement.read", "dm.settlement.detail", "dm.app.read", "dm.app.create",
                "dm.app.rotate", "dm.profile.read", "dm.profile.update", "dm.refund.apply", "dm.profile.submit")));
        when(partnerSummaryApi.summarize(any(), any(), any(), any()))
                .thenReturn(new PartnerSummaryApi.TradeSummary(0, 0, 0));
        when(queryService.pendingSettleFen("DMT1")).thenReturn(0L);
        when(tradeService.page(any(), any(), any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(PageResult.of(List.of(order()), 1, false));
        when(tradeService.query(any())).thenReturn(order());
        when(queryService.settlements("DMT1")).thenReturn(List.of());
        SettleOrderPO so = new SettleOrderPO(); so.settleNo = "ST1"; so.tenantId = "DMT1";
        when(settleService.require("DMT1", "ST1")).thenReturn(so);
        when(entityService.listApps("DMT1")).thenReturn(List.of());
        when(entityService.list("mch_app", "DMT1")).thenReturn(List.of());
        when(credentialService.provisionSecretOnce(any(), any(), any())).thenReturn("abcd");
        com.pay.milipay.merchant.service.AppCredentialService.SecretView sv =
                new AppCredentialService.SecretView("A1", "AS1", "abcd");
        when(credentialService.rotateSecret("DMT1", "A1")).thenReturn(sv);
        when(adminService.merchantProfileByTenant("DMT1", "M1")).thenReturn(mchView());
        when(adminService.updateMerchantProfile(any(), any(), any())).thenReturn(mchView());
        // S12：应用标识由服务端生成，控制器以 createApp 返回值回传。
        when(adminService.createApp(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(new MerchantAdminService.AppView(1L, "A1", "DMT1", "M1", "app",
                        "ACTIVE", "HMAC_SHA256", null));
        when(adminService.submitMerchantProfile(any(), any(), any())).thenReturn(
                new MerchantAdminService.MchChangeView(1L, "CH1", "DMT1", "M1", "SUBJECT",
                        "DIRECT_PROFILE", "", "PENDING", "U1"));
        when(refundService.applyPending(any())).thenReturn(
                new RefundService.RefundView("RF1", "O1", "P1", 100L, 100L, 0L, "APPLIED", null));

        mvc.perform(get("/v1/dm/home")).andExpect(status().isOk());
        mvc.perform(get("/v1/dm/trades")).andExpect(status().isOk());
        mvc.perform(get("/v1/dm/trades/detail").param("pay_no", "P1")).andExpect(status().isOk());
        mvc.perform(get("/v1/dm/settlements")).andExpect(status().isOk());
        mvc.perform(get("/v1/dm/settlements/detail").param("settle_no", "ST1")).andExpect(status().isOk());
        mvc.perform(get("/v1/dm/apps")).andExpect(status().isOk());
        mvc.perform(post("/v1/dm/apps").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appId\":\"A1\",\"appName\":\"app\",\"notifyUrl\":\"https://x/cb\","
                                + "\"ipWhitelist\":\"127.0.0.1\",\"sceneCodes\":\"S1\"}"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.data.secret_tail").value("abcd"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.data.app_secret").isNotEmpty());
        mvc.perform(post("/v1/dm/apps/rotate").param("app_id", "A1")).andExpect(status().isOk());
        mvc.perform(get("/v1/dm/profile")).andExpect(status().isOk());
        mvc.perform(post("/v1/dm/profile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mchName\":\"新名\"}")).andExpect(status().isOk());
        mvc.perform(post("/v1/dm/profile/submit")).andExpect(status().isOk());
        // S04：改名端点（名称变更→SUBJECT 变更单）与 submit 端点各自走一次幂等建单，共 2 次
        org.mockito.Mockito.verify(adminService, org.mockito.Mockito.times(2))
                .submitMerchantProfile(any(), any(), any());
        mvc.perform(post("/v1/dm/refunds").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"payNo\":\"P1\",\"outRefundNo\":\"O1\",\"amount\":100}"))
                .andExpect(status().isOk());
    }

    @Test
    void crossMerchantTradeDetailIs404() throws Exception {
        SecurityContext.set(claims(List.of("dm.trade.detail")));
        TradeOrderService.OrderView other = new TradeOrderService.OrderView("P9", "O9", "M2", "A1", "S1",
                100, 1, 100L, "WXPAY", "SRC1", "SUCCESS", "SUCCESS", java.time.LocalDateTime.now(),
                null, null, null, null);
        when(tradeService.query(any())).thenReturn(other);
        mvc.perform(get("/v1/dm/trades/detail").param("pay_no", "P9"))
                .andExpect(status().isNotFound());
    }

    @Test
    void blankTenantIs403() throws Exception {
        SecurityContext.set(new TokenClaims("U1", " ", "0", List.of("DM"),
                List.of("dm.home.read"), DataScope.DIRECT_MERCHANT, "DM", "DIRECT",
                0L, Long.MAX_VALUE, 1, "S1", false, false));
        mvc.perform(get("/v1/dm/home")).andExpect(status().isForbidden());
    }

    @Test
    void blankTenantCoversAllFiveControllerBranches() throws Exception {
        SecurityContext.set(new TokenClaims("U1", " ", "0", List.of("DM"),
                List.of("dm.home.read", "dm.trade.read", "dm.settlement.read", "dm.app.read",
                        "dm.profile.read", "dm.refund.apply"),
                DataScope.DIRECT_MERCHANT, "DM", "DIRECT", 0L, Long.MAX_VALUE, 1,
                "S1", false, false));
        String[] gets = {"/v1/dm/home", "/v1/dm/trades", "/v1/dm/settlements", "/v1/dm/apps",
                "/v1/dm/profile"};
        for (String path : gets) {
            mvc.perform(get(path)).andExpect(status().isForbidden());
        }
        mvc.perform(post("/v1/dm/refunds").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    private static TradeOrderService.OrderView order() {
        return new TradeOrderService.OrderView("P1", "O1", "M1", "A1", "S1", 100, 1, 100L,
                "WXPAY", "SRC1", "SUCCESS", "SUCCESS", LocalDateTime.now(), LocalDateTime.now(),
                LocalDateTime.now(), null, null);
    }

    private static MerchantAdminService.MchView mchView() {
        return new MerchantAdminService.MchView(1L, "M1", "DMT1", "直接商户", "0", "DIRECT",
                "C1", "ACTIVE", "L1", null, null, null);
    }

    private static TokenClaims claims(List<String> permissions) {
        return new TokenClaims("U1", "DMT1", "0", List.of("DM"), permissions,
                DataScope.DIRECT_MERCHANT, "DM", "DIRECT", 0L, Long.MAX_VALUE, 1,
                "S1", false, false);
    }
}
