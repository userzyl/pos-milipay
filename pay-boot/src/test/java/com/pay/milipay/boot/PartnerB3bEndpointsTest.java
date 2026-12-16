package com.pay.milipay.boot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.boot.security.PermissionInterceptor;
import com.pay.milipay.boot.web.GlobalExceptionHandler;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.route.RouteApi;
import com.pay.milipay.govern.controller.partner.PartnerTicketController;
import com.pay.milipay.govern.repository.model.TicketMessagePO;
import com.pay.milipay.govern.repository.model.TicketPO;
import com.pay.milipay.govern.service.TicketAlertService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.route.controller.partner.PartnerRouteController;
import com.pay.milipay.settle.controller.partner.PartnerFinanceController;
import com.pay.milipay.settle.repository.model.InvoicePO;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.service.InvoiceService;
import com.pay.milipay.settle.service.ProfitService;
import com.pay.milipay.settle.service.SettleQueryService;
import com.pay.milipay.settle.service.SettleService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** B3b 三个 partner 控制器：成功、403、tenant 隔离、跨租户 404、字段裁剪与回复。 */
class PartnerB3bEndpointsTest {

    private RouteApi routeApi;
    private MerchantQueryApi merchantQueryApi;
    private ProfitService profitService;
    private SettleQueryService queryService;
    private SettleService settleService;
    private InvoiceService invoiceService;
    private TicketAlertService ticketService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        routeApi = mock(RouteApi.class);
        merchantQueryApi = mock(MerchantQueryApi.class);
        profitService = mock(ProfitService.class);
        queryService = mock(SettleQueryService.class);
        settleService = mock(SettleService.class);
        invoiceService = mock(InvoiceService.class);
        ticketService = mock(TicketAlertService.class);
        mvc = MockMvcBuilders.standaloneSetup(
                        new PartnerRouteController(routeApi, merchantQueryApi),
                        new PartnerFinanceController(profitService, queryService, settleService, invoiceService),
                        new PartnerTicketController(ticketService))
                .addInterceptors(new PermissionInterceptor(new ObjectMapper(), null))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    @Test
    void routeViewReturnsWhitelistedVoWithoutCostOrWeight() throws Exception {
        SecurityContext.set(claims(List.of("sp.route.view")));
        when(merchantQueryApi.find("T1", "M1")).thenReturn(Optional.of(
                new MerchantQueryApi.MerchantSnapshot("M1", "T1", "SP1", "ACTIVE", "INDIRECT", "C1", "L1")));
        when(routeApi.decide(any())).thenReturn(new RouteApi.RouteDecision(true, "S1", "WXPAY",
                null, List.of(new RouteApi.Candidate("S1", "WXPAY", 99L, 7)),
                List.of(new RouteApi.Elimination("S2", "COST", "成本过高")), 100L, 3L, "SP1"));

        mvc.perform(post("/v1/partner/route-view")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mchNo\":\"M1\",\"channelCode\":\"WXPAY\",\"scene\":\"S1\",\"amountFen\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.selectedSourceNo").value("S1"))
                .andExpect(jsonPath("$.data.candidates[0].sourceNo").value("S1"))
                .andExpect(jsonPath("$.data.eliminated[0].reason").value("成本过高"))
                .andExpect(content().string(Matchers.not(Matchers.containsString("costFen"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("weight"))))
                .andExpect(content().string(Matchers.not(Matchers.containsString("totalWeight"))));
        verify(routeApi).decide(org.mockito.ArgumentMatchers.argThat(c ->
                "T1".equals(c.tenantId()) && "M1".equals(c.mchNo())));
    }

    @Test
    void routeViewRejectsMerchantOfAnotherServiceProvider() throws Exception {
        SecurityContext.set(claims(List.of("sp.route.view")));
        when(merchantQueryApi.find("T1", "M_OTHER")).thenReturn(Optional.of(
                new MerchantQueryApi.MerchantSnapshot("M_OTHER", "T1", "SP2", "ACTIVE", "INDIRECT", "C1", "L1")));

        mvc.perform(post("/v1/partner/route-view")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mchNo\":\"M_OTHER\",\"scene\":\"S1\",\"amountFen\":100}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void financeEndpointsSucceedAndUseTokenTenant() throws Exception {
        SecurityContext.set(claims(List.of("sp.profit.read", "sp.profit.detail",
                "sp.settlement.read", "sp.settlement.detail", "sp.invoice.read",
                "sp.invoice.detail", "sp.invoice.apply")));
        InvoicePO applied = new InvoicePO();
        applied.invoiceNo = "IV1";
        applied.invoiceType = "BLUE";
        applied.status = "APPLIED";
        applied.period = "202612";
        when(invoiceService.apply(any(), any(), any(), anyLong(), anyInt(), any(), any()))
                .thenReturn(applied);

        mvc.perform(get("/v1/partner/profits")).andExpect(status().isOk());
        verify(profitService).list("T1");
        mvc.perform(get("/v1/partner/profits/detail").param("profit_no", "PF1"))
                .andExpect(status().isOk());
        verify(profitService).detail("T1", "PF1");
        mvc.perform(get("/v1/partner/settlements")).andExpect(status().isOk());
        verify(queryService).settlements("T1");
        mvc.perform(get("/v1/partner/settlements/detail").param("settle_no", "ST1"))
                .andExpect(status().isOk());
        verify(settleService).require("T1", "ST1");
        mvc.perform(get("/v1/partner/invoices")).andExpect(status().isOk());
        verify(invoiceService).list("T1");
        mvc.perform(get("/v1/partner/invoices/detail").param("invoice_no", "IV1"))
                .andExpect(status().isOk());
        verify(invoiceService).detail("T1", "IV1");
        mvc.perform(post("/v1/partner/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scope\":\"SERVICE_FEE\",\"period\":\"202612\",\"amount\":1060,"
                                + "\"taxRateBp\":600,\"buyerName\":\"Buyer\",\"requestNo\":\"REQ-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invoiceType").value("BLUE"))
                .andExpect(jsonPath("$.data.status").value("APPLIED"))
                .andExpect(jsonPath("$.data.period").value("202612"));
        verify(invoiceService).apply("T1", "SERVICE_FEE", "202612", 1060L, 600, "Buyer", "REQ-1");
    }

    @Test
    void financeDetailCrossTenantIs404AndBlankTenantIs403() throws Exception {
        SecurityContext.set(claims(List.of("sp.invoice.detail")));
        when(invoiceService.detail("T1", "IV_OTHER")).thenThrow(
                new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        mvc.perform(get("/v1/partner/invoices/detail").param("invoice_no", "IV_OTHER"))
                .andExpect(status().isNotFound());

        SecurityContext.set(claimsWithTenant("", List.of("sp.invoice.read")));
        mvc.perform(get("/v1/partner/invoices")).andExpect(status().isForbidden());
    }

    @Test
    void financeApplyRejectsCumulativeOverLimit() throws Exception {
        SecurityContext.set(claims(List.of("sp.invoice.apply")));
        when(invoiceService.apply(any(), any(), any(), anyLong(), anyInt(), any(), any()))
                .thenThrow(new BizException(CommonErrorCode.AMOUNT_EXCEEDED));

        mvc.perform(post("/v1/partner/invoices")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scope\":\"SERVICE_FEE\",\"period\":\"202612\",\"amount\":5000,"
                                + "\"taxRateBp\":600,\"buyerName\":\"Buyer\",\"requestNo\":\"REQ-2\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("10100003"));
    }

    @Test
    void ticketEndpointsSucceedIncludingReply() throws Exception {
        SecurityContext.set(claims(List.of("sp.ticket.read", "sp.ticket.detail",
                "sp.ticket.create", "sp.ticket.reply")));
        TicketMessagePO message = new TicketMessagePO();
        message.ticketNo = "TK1";
        message.tenantId = "T1";
        message.senderType = "PARTNER";
        message.content = "已收到";
        TicketPO createdTicket = new TicketPO();
        createdTicket.ticketNo = "TK2";
        createdTicket.ticketType = "TECH";
        createdTicket.createdAt = LocalDateTime.of(2026, 12, 5, 10, 0);
        when(ticketService.reply("T1", "TK1", "PARTNER", "U1", "已收到")).thenReturn(message);
        when(ticketService.createTicket("TECH", "T1", "P1", "PARTNER", "无法登录"))
                .thenReturn(createdTicket);

        mvc.perform(get("/v1/partner/tickets")).andExpect(status().isOk());
        verify(ticketService).ticketsByTenant("T1", null);
        mvc.perform(get("/v1/partner/tickets/detail").param("ticket_no", "TK1"))
                .andExpect(status().isOk());
        verify(ticketService).ticket("T1", "TK1");
        mvc.perform(post("/v1/partner/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticketType\":\"TECH\",\"priority\":\"P1\",\"subject\":\"无法登录\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.firstRespDeadline").isNotEmpty());
        verify(ticketService).createTicket("TECH", "T1", "P1", "PARTNER", "无法登录");
        mvc.perform(post("/v1/partner/tickets/reply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticketNo\":\"TK1\",\"content\":\"已收到\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.senderType").value("PARTNER"))
                .andExpect(jsonPath("$.data.content").value("已收到"));
    }

    @Test
    void ticketReplyCrossTenantIs404() throws Exception {
        SecurityContext.set(claims(List.of("sp.ticket.reply")));
        when(ticketService.reply("T1", "TK_OTHER", "PARTNER", "U1", "x")).thenThrow(
                new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));

        mvc.perform(post("/v1/partner/tickets/reply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticketNo\":\"TK_OTHER\",\"content\":\"x\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void everyB3bPartnerEndpointReturns403WithoutPermission() throws Exception {
        SecurityContext.set(claims(List.of()));
        List<MockHttpServletRequestBuilder> requests = List.of(
                json(post("/v1/partner/route-view")),
                get("/v1/partner/profits"),
                get("/v1/partner/profits/detail").param("profit_no", "PF1"),
                get("/v1/partner/settlements"),
                get("/v1/partner/settlements/detail").param("settle_no", "ST1"),
                get("/v1/partner/invoices"),
                get("/v1/partner/invoices/detail").param("invoice_no", "IV1"),
                json(post("/v1/partner/invoices")),
                get("/v1/partner/tickets"),
                get("/v1/partner/tickets/detail").param("ticket_no", "TK1"),
                json(post("/v1/partner/tickets")),
                json(post("/v1/partner/tickets/reply")));
        for (MockHttpServletRequestBuilder request : requests) {
            mvc.perform(request).andExpect(status().isForbidden());
        }
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder) {
        return builder.contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    private static TokenClaims claims(List<String> permissions) {
        return claimsWithTenant("T1", permissions);
    }

    private static TokenClaims claimsWithTenant(String tenantId, List<String> permissions) {
        return new TokenClaims("U1", tenantId, "SP1", List.of("SP_ADMIN"), permissions,
                DataScope.SERVICE_PROVIDER, "MGMT", "normal", 0L, Long.MAX_VALUE, 1,
                "S1", false, false);
    }
}
