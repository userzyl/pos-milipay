package com.pay.milipay.boot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.boot.security.PermissionInterceptor;
import com.pay.milipay.boot.web.GlobalExceptionHandler;
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.govern.controller.merchant.MerchantTicketController;
import com.pay.milipay.govern.repository.model.TicketMessagePO;
import com.pay.milipay.govern.repository.model.TicketPO;
import com.pay.milipay.govern.service.TicketAlertService;
import com.pay.milipay.identity.controller.merchant.MerchantStaffController;
import com.pay.milipay.identity.service.IdentityAdminService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.controller.merchant.MerchantEntitySelfController;
import com.pay.milipay.merchant.service.AppCredentialService;
import com.pay.milipay.merchant.service.MerchantEntityService;
import com.pay.milipay.recon.controller.merchant.MerchantReconController;
import com.pay.milipay.recon.service.MerchantReconQueryService;
import com.pay.milipay.reverse.controller.merchant.MerchantRefundController;
import com.pay.milipay.reverse.service.RefundService;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** B4b：工单枚举、动作端点成功/403/tenant 空。 */
class MerchantB4bEndpointsTest {

    private RefundService refundService;
    private MerchantReconQueryService reconService;
    private TicketAlertService ticketService;
    private MerchantEntityService entityService;
    private AppCredentialService appCredentialService;
    private IdentityAdminService identityService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        refundService = mock(RefundService.class);
        reconService = mock(MerchantReconQueryService.class);
        ticketService = mock(TicketAlertService.class);
        entityService = mock(MerchantEntityService.class);
        appCredentialService = mock(AppCredentialService.class);
        identityService = mock(IdentityAdminService.class);
        mvc = MockMvcBuilders.standaloneSetup(
                        new MerchantRefundController(refundService),
                        new MerchantReconController(reconService),
                        new MerchantTicketController(ticketService),
                        new MerchantEntitySelfController(entityService, appCredentialService),
                        new MerchantStaffController(identityService))
                .addInterceptors(new PermissionInterceptor(new ObjectMapper(), null))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    @Test
    void ticketCreateAndReplyUseMerchantEnum() throws Exception {
        SecurityContext.set(claims(List.of("mch.ticket.create", "mch.ticket.reply")));
        TicketPO ticket = new TicketPO();
        ticket.ticketNo = "TK1";
        ticket.tenantId = "t1";
        ticket.ticketType = "TECH";
        ticket.source = "MERCHANT";
        when(ticketService.createTicket("TECH", "t1", "P1", "MERCHANT", "无法登录"))
                .thenReturn(ticket);
        TicketMessagePO message = new TicketMessagePO();
        message.ticketNo = "TK1";
        message.senderType = "MERCHANT";
        message.content = "已收到";
        when(ticketService.reply("t1", "TK1", "MERCHANT", "U1", "已收到")).thenReturn(message);

        mvc.perform(post("/v1/mch/tickets").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticketType\":\"TECH\",\"priority\":\"P1\",\"subject\":\"无法登录\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.source").value("MERCHANT"));
        mvc.perform(post("/v1/mch/tickets/reply").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ticketNo\":\"TK1\",\"content\":\"已收到\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.senderType").value("MERCHANT"));
        verify(ticketService).createTicket("TECH", "t1", "P1", "MERCHANT", "无法登录");
        verify(ticketService).reply("t1", "TK1", "MERCHANT", "U1", "已收到");
    }

    @Test
    void actionEndpointsSucceed() throws Exception {
        SecurityContext.set(claims(List.of("mch.refund.approve", "mch.refund.execute",
                "mch.recon.download", "mch.store.status", "mch.terminal.unbind",
                "mch.app.rotate", "mch.app.status", "mch.staff.create", "mch.staff.role",
                "mch.staff.status")));
        when(refundService.approve("t1", "RF1", "U1")).thenReturn(refundView("APPROVING"));
        when(refundService.execute("t1", "RF1", "U1")).thenReturn(refundView("PROCESSING"));
        when(reconService.downloadCsv("t1", "B1")).thenReturn("detail_no,pay_no\nD1,P1\n");
        when(entityService.updateStatus("store", 1L, "t1", "DISABLED")).thenReturn(Map.of("id", 1));
        when(entityService.unbindTerminal(2L, "t1")).thenReturn(Map.of("id", 2));
        when(appCredentialService.rotateSecret("t1", "A1"))
                .thenReturn(new AppCredentialService.SecretView("A1", "AS1", "abcd"));
        when(entityService.updateAppStatus("t1", "A1", "DISABLED")).thenReturn(Map.of("appId", "A1"));
        when(identityService.createStaff("t1", "staff1", "MCH_ADMIN", "U1"))
                .thenReturn(Map.of("userNo", "U2"));
        when(identityService.updateStaffRole("t1", "U2", "MCH_ADMIN", "U1"))
                .thenReturn(Map.of("userNo", "U2"));
        when(identityService.updateStaffStatus("t1", "U2", "DISABLED"))
                .thenReturn(Map.of("userNo", "U2"));

        mvc.perform(json(post("/v1/mch/refunds/approve"), "{\"refundNo\":\"RF1\"}"))
                .andExpect(status().isOk());
        mvc.perform(json(post("/v1/mch/refunds/execute"), "{\"refundNo\":\"RF1\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/v1/mch/recon/batches/download").param("batch_no", "B1"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("recon-B1.csv")));
        mvc.perform(json(post("/v1/mch/stores/status"), "{\"id\":1,\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk());
        mvc.perform(json(post("/v1/mch/terminals/unbind"), "{\"id\":2}"))
                .andExpect(status().isOk());
        mvc.perform(json(post("/v1/mch/apps/rotate"), "{\"appId\":\"A1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.secretTail").value("abcd"));
        mvc.perform(json(post("/v1/mch/apps/status"), "{\"appId\":\"A1\",\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk());
        mvc.perform(json(post("/v1/mch/staff"), "{\"loginName\":\"staff1\",\"roleCode\":\"MCH_ADMIN\"}"))
                .andExpect(status().isOk());
        mvc.perform(json(post("/v1/mch/staff/role"), "{\"userNo\":\"U2\",\"roleCode\":\"MCH_ADMIN\"}"))
                .andExpect(status().isOk());
        mvc.perform(json(post("/v1/mch/staff/status"), "{\"userNo\":\"U2\",\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void originalB4bEndpointsSucceedAndAppListShowsSecretTail() throws Exception {
        SecurityContext.set(claims(List.of("mch.refund.read", "mch.refund.detail", "mch.refund.apply",
                "mch.recon.read", "mch.recon.detail", "mch.store.read", "mch.store.write",
                "mch.terminal.read", "mch.terminal.write", "mch.app.read", "mch.app.write",
                "mch.staff.read", "mch.ticket.read", "mch.ticket.detail")));
        when(refundService.list("t1")).thenReturn(List.of());
        when(refundService.query("t1", "RF1", null)).thenReturn(refundView("APPLIED"));
        when(refundService.applyPending(any())).thenReturn(refundView("APPLIED"));
        when(reconService.batches("t1")).thenReturn(List.of());
        when(reconService.batch("t1", "B1")).thenReturn(
                new MerchantReconQueryService.BatchView("B1", LocalDate.of(2026, 12, 5), 1, "DIFF_PENDING"));
        when(entityService.list("store", "t1")).thenReturn(List.of());
        when(entityService.list("terminal", "t1")).thenReturn(List.of());
        when(entityService.listApps("t1")).thenReturn(List.of(
                Map.of("appId", "A1", "secretTail", "abcd")));
        when(entityService.save(any(), any(), any())).thenReturn(Map.of("ok", true));
        when(identityService.accounts(any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(PageResult.of(List.of(), 0, false));
        when(ticketService.ticketsByTenant("t1", null)).thenReturn(List.of());
        TicketPO ticket = new TicketPO();
        ticket.ticketNo = "TK1";
        ticket.tenantId = "t1";
        when(ticketService.ticket("t1", "TK1")).thenReturn(ticket);

        mvc.perform(get("/v1/mch/refunds")).andExpect(status().isOk());
        mvc.perform(get("/v1/mch/refunds/detail").param("refund_no", "RF1")).andExpect(status().isOk());
        mvc.perform(json(post("/v1/mch/refunds"), "{\"payNo\":\"P1\",\"outRefundNo\":\"O1\",\"amount\":100}"))
                .andExpect(status().isOk());
        mvc.perform(get("/v1/mch/recon/batches")).andExpect(status().isOk());
        mvc.perform(get("/v1/mch/recon/batches/detail").param("batch_no", "B1"))
                .andExpect(status().isOk());
        mvc.perform(get("/v1/mch/stores")).andExpect(status().isOk());
        mvc.perform(json(post("/v1/mch/stores"), "{\"storeNo\":\"S1\",\"storeName\":\"店\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/v1/mch/terminals")).andExpect(status().isOk());
        mvc.perform(json(post("/v1/mch/terminals"), "{\"terminalNo\":\"T1\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/v1/mch/apps")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].secretTail").value("abcd"));
        mvc.perform(json(post("/v1/mch/apps"), "{\"appId\":\"A1\",\"appName\":\"应用\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/v1/mch/staff")).andExpect(status().isOk());
        mvc.perform(get("/v1/mch/tickets")).andExpect(status().isOk());
        mvc.perform(get("/v1/mch/tickets/detail").param("ticket_no", "TK1"))
                .andExpect(status().isOk());
    }

    @Test
    void everyB4bEndpointReturns403WithoutPermission() throws Exception {
        SecurityContext.set(claims(List.of()));
        List<MockHttpServletRequestBuilder> requests = List.of(
                get("/v1/mch/refunds"),
                get("/v1/mch/refunds/detail").param("refund_no", "RF1"),
                json(post("/v1/mch/refunds"), "{}"),
                json(post("/v1/mch/refunds/approve"), "{}"),
                json(post("/v1/mch/refunds/execute"), "{}"),
                get("/v1/mch/recon/batches"),
                get("/v1/mch/recon/batches/detail").param("batch_no", "B1"),
                get("/v1/mch/recon/batches/download").param("batch_no", "B1"),
                get("/v1/mch/stores"),
                json(post("/v1/mch/stores"), "{}"),
                json(post("/v1/mch/stores/status"), "{}"),
                get("/v1/mch/terminals"),
                json(post("/v1/mch/terminals"), "{}"),
                json(post("/v1/mch/terminals/unbind"), "{}"),
                get("/v1/mch/apps"),
                json(post("/v1/mch/apps"), "{}"),
                json(post("/v1/mch/apps/rotate"), "{}"),
                json(post("/v1/mch/apps/status"), "{}"),
                get("/v1/mch/staff"),
                json(post("/v1/mch/staff"), "{}"),
                json(post("/v1/mch/staff/role"), "{}"),
                json(post("/v1/mch/staff/status"), "{}"),
                get("/v1/mch/tickets"),
                get("/v1/mch/tickets/detail").param("ticket_no", "TK1"),
                json(post("/v1/mch/tickets"), "{}"),
                json(post("/v1/mch/tickets/reply"), "{}"));
        for (MockHttpServletRequestBuilder request : requests) {
            mvc.perform(request).andExpect(status().isForbidden());
        }
    }

    @Test
    void blankTenantIs403() throws Exception {
        SecurityContext.set(claimsWithTenant(" ", List.of("mch.ticket.read")));
        mvc.perform(get("/v1/mch/tickets")).andExpect(status().isForbidden());
    }

    private static RefundService.RefundView refundView(String status) {
        return new RefundService.RefundView("RF1", "O1", "P1", 100L, 100L, 0L, status, null);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder,
                                                       String body) {
        return builder.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static TokenClaims claims(List<String> permissions) {
        return claimsWithTenant("t1", permissions);
    }

    private static TokenClaims claimsWithTenant(String tenantId, List<String> permissions) {
        return new TokenClaims("U1", tenantId, "M1", List.of("MCH_ADMIN"), permissions,
                DataScope.MERCHANT, "MCH", "normal", 0L, Long.MAX_VALUE, 1,
                "S1", false, false);
    }
}
