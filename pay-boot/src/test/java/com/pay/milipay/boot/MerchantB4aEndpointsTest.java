package com.pay.milipay.boot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.boot.security.PermissionInterceptor;
import com.pay.milipay.boot.web.GlobalExceptionHandler;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.trade.PartnerSummaryApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.controller.merchant.MerchantSelfController;
import com.pay.milipay.merchant.service.MerchantAdminService;
import com.pay.milipay.settle.controller.merchant.MerchantFinanceController;
import com.pay.milipay.settle.controller.merchant.MerchantHomeController;
import com.pay.milipay.settle.repository.model.InvoicePO;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.service.InvoiceService;
import com.pay.milipay.settle.service.SettleQueryService;
import com.pay.milipay.settle.service.SettleService;
import com.pay.milipay.trade.controller.merchant.MerchantTradeController;
import com.pay.milipay.trade.service.TradeOrderService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** B4a 商户端 10 端点：成功、403、tenant 空、当前 mch 隔离、字段与发票申请态。 */
class MerchantB4aEndpointsTest {

    private MerchantQueryApi merchantQueryApi;
    private PartnerSummaryApi partnerSummaryApi;
    private SettleQueryService queryService;
    private SettleService settleService;
    private InvoiceService invoiceService;
    private TradeOrderService tradeOrderService;
    private MerchantAdminService merchantAdminService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        merchantQueryApi = mock(MerchantQueryApi.class);
        partnerSummaryApi = mock(PartnerSummaryApi.class);
        queryService = mock(SettleQueryService.class);
        settleService = mock(SettleService.class);
        invoiceService = mock(InvoiceService.class);
        tradeOrderService = mock(TradeOrderService.class);
        merchantAdminService = mock(MerchantAdminService.class);
        mvc = MockMvcBuilders.standaloneSetup(
                        new MerchantHomeController(merchantQueryApi, partnerSummaryApi, queryService),
                        new MerchantTradeController(tradeOrderService, merchantQueryApi),
                        new MerchantFinanceController(queryService, settleService, invoiceService,
                                merchantQueryApi, List.of()),
                        new MerchantSelfController(merchantAdminService, merchantQueryApi))
                .addInterceptors(new PermissionInterceptor(new ObjectMapper(), null))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
        when(merchantQueryApi.findPrimaryByTenant("t1")).thenReturn(Optional.of(
                new MerchantQueryApi.MerchantSnapshot("M1", "t1", "SP1", "ACTIVE", "INDIRECT", "C1", "L1")));
    }

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    @Test
    void allMerchantEndpointsSucceedAndUseCurrentMerchant() throws Exception {
        SecurityContext.set(claims(List.of("mch.home.read", "mch.trade.read", "mch.trade.detail",
                "mch.settlement.read", "mch.settlement.detail", "mch.invoice.read",
                "mch.invoice.detail", "mch.invoice.apply", "mch.profile.read", "mch.profile.update")));
        when(partnerSummaryApi.summarize(eq("t1"), eq(List.of("M1")), any(), any()))
                .thenReturn(new PartnerSummaryApi.TradeSummary(1000, 2, 1));
        when(queryService.pendingSettleFen("t1")).thenReturn(500L);
        when(tradeOrderService.search(argThat(q -> q != null && "t1".equals(q.tenantId)
                        && "M1".equals(q.mchNo)), eq(1), eq(20)))
                .thenReturn(new TradeOrderService.SearchResult(
                        List.of(order("P1", "M1")), 1, false, null, false));
        when(tradeOrderService.query(any())).thenReturn(order("P1", "M1"));
        when(queryService.settlements("t1")).thenReturn(List.of());
        SettleOrderPO settle = new SettleOrderPO();
        settle.settleNo = "ST1";
        settle.tenantId = "t1";
        when(settleService.require("t1", "ST1")).thenReturn(settle);
        when(invoiceService.list("t1")).thenReturn(List.of());
        when(invoiceService.detail("t1", "IV1")).thenReturn(appliedInvoice());
        when(invoiceService.apply("t1", "SERVICE_FEE", "202612", 1060L, 600, "Buyer", "REQ-1"))
                .thenReturn(appliedInvoice());
        when(merchantAdminService.merchantProfileByTenant("t1", "M1")).thenReturn(mchView("旧名"));
        when(merchantAdminService.updateMerchantProfile(eq("t1"), eq("M1"), any()))
                .thenReturn(mchView("新名"));

        mvc.perform(get("/v1/mch/home")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.todayAmountFen").value(1000));
        // 客户端 mch_no 被忽略，列表只按当前 M1。
        mvc.perform(get("/v1/mch/trades").param("mch_no", "M2")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].paidAt").isNotEmpty())
                .andExpect(jsonPath("$.data.list[0].createdAt").isNotEmpty());
        verify(tradeOrderService).search(argThat(q -> q != null && "t1".equals(q.tenantId)
                && "M1".equals(q.mchNo)), eq(1), eq(20));
        mvc.perform(get("/v1/mch/trades/detail").param("pay_no", "P1")).andExpect(status().isOk());
        mvc.perform(get("/v1/mch/settlements")).andExpect(status().isOk());
        mvc.perform(get("/v1/mch/settlements/detail").param("settle_no", "ST1"))
                .andExpect(status().isOk());
        mvc.perform(get("/v1/mch/invoices")).andExpect(status().isOk());
        mvc.perform(get("/v1/mch/invoices/detail").param("invoice_no", "IV1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPLIED"))
                .andExpect(jsonPath("$.data.period").value("202612"));
        mvc.perform(post("/v1/mch/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scope\":\"SERVICE_FEE\",\"period\":\"202612\",\"amount\":1060,"
                                + "\"taxRateBp\":600,\"buyerName\":\"Buyer\",\"requestNo\":\"REQ-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invoiceType").value("BLUE"))
                .andExpect(jsonPath("$.data.status").value("APPLIED"));
        verify(invoiceService).apply("t1", "SERVICE_FEE", "202612", 1060L, 600, "Buyer", "REQ-1");
        mvc.perform(get("/v1/mch/profile")).andExpect(status().isOk());
        // §6.11.1：商户名称/类目属主体信息，不允许在通用编辑里直改，必须走商户变更申请。
        mvc.perform(post("/v1/mch/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mch_name\":\"新名\",\"category_code\":\"C2\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void invoiceApplyCumulativeOverLimitIs400() throws Exception {
        SecurityContext.set(claims(List.of("mch.invoice.apply")));
        when(invoiceService.apply(any(), any(), any(), anyLong(), anyInt(), any(), any()))
                .thenThrow(new BizException(CommonErrorCode.AMOUNT_EXCEEDED));

        mvc.perform(post("/v1/mch/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"period\":\"202612\",\"amount\":5000,\"taxRateBp\":600,"
                                + "\"buyerName\":\"B\",\"requestNo\":\"REQ-2\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("10100003"));
    }

    @Test
    void invoiceApplyRequiresPeriod() throws Exception {
        SecurityContext.set(claims(List.of("mch.invoice.apply")));
        mvc.perform(post("/v1/mch/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1000,\"taxRateBp\":600,\"buyerName\":\"B\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void crossMerchantTradeDetailIs404() throws Exception {
        SecurityContext.set(claims(List.of("mch.trade.detail")));
        when(tradeOrderService.query(any())).thenReturn(order("P9", "M2"));

        mvc.perform(get("/v1/mch/trades/detail").param("pay_no", "P9"))
                .andExpect(status().isNotFound());
    }

    @Test
    void everyMerchantEndpointReturns403WithoutPermission() throws Exception {
        SecurityContext.set(claims(List.of()));
        List<MockHttpServletRequestBuilder> requests = List.of(
                get("/v1/mch/home"),
                get("/v1/mch/trades"),
                get("/v1/mch/trades/detail").param("pay_no", "P1"),
                get("/v1/mch/settlements"),
                get("/v1/mch/settlements/detail").param("settle_no", "ST1"),
                get("/v1/mch/invoices"),
                get("/v1/mch/invoices/detail").param("invoice_no", "IV1"),
                json(post("/v1/mch/invoices")),
                get("/v1/mch/profile"),
                json(post("/v1/mch/profile")));
        for (MockHttpServletRequestBuilder request : requests) {
            mvc.perform(request).andExpect(status().isForbidden());
        }
    }

    @Test
    void blankTenantIsRejected() throws Exception {
        SecurityContext.set(claimsWithTenant(" ", List.of("mch.trade.read")));
        mvc.perform(get("/v1/mch/trades")).andExpect(status().isForbidden());
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder) {
        return builder.contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    private static TradeOrderService.OrderView order(String payNo, String mchNo) {
        return new TradeOrderService.OrderView(payNo, "O1", mchNo, "A1", "S1",
                1000, 6, 1000L, "WXPAY", "SRC1", "SUCCESS", "SUCCESS",
                LocalDateTime.of(2026, 12, 5, 10, 0), LocalDateTime.of(2026, 12, 5, 10, 0),
                LocalDateTime.of(2026, 12, 5, 9, 59), null, null);
    }

    private static InvoicePO appliedInvoice() {
        InvoicePO po = new InvoicePO();
        po.invoiceNo = "IV1";
        po.tenantId = "t1";
        po.invoiceType = "BLUE";
        po.period = "202612";
        po.status = "APPLIED";
        return po;
    }

    private static MerchantAdminService.MchView mchView(String name) {
        return new MerchantAdminService.MchView(1L, "M1", "t1", name, "SP1", "INDIRECT",
                "C1", "ACTIVE", "L1", null, null, null);
    }

    private static TokenClaims claims(List<String> permissions) {
        return claimsWithTenant("t1", permissions);
    }

    private static TokenClaims claimsWithTenant(String tenantId, List<String> permissions) {
        return new TokenClaims("U1", tenantId, "SP1", List.of("MCH_ADMIN"), permissions,
                DataScope.MERCHANT, "MCH", "normal", 0L, Long.MAX_VALUE, 1,
                "S1", false, false);
    }
}
