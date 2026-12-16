package com.pay.milipay.boot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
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
import com.pay.milipay.govern.controller.admin.AnnouncementAdminController;
import com.pay.milipay.govern.controller.merchant.MerchantAnnouncementController;
import com.pay.milipay.govern.controller.partner.PartnerAnnouncementController;
import com.pay.milipay.govern.repository.model.AnnouncementPO;
import com.pay.milipay.govern.service.AnnouncementService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * GV-31 公告端点：管理端 5 端点 + 商户/服务商读端点。
 * 覆盖成功、逐码缺失 403、数据域不匹配 403、端侧 tenant 只取令牌、
 * 公开展示裁剪治理字段、404/409 错误码映射。
 */
class AnnouncementEndpointsTest {

    private static final List<String> ADMIN_CODES = List.of(
            "gov.announcement.page", "gov.announcement.detail", "gov.announcement.write",
            "gov.announcement.publish", "gov.announcement.offline");

    private AnnouncementService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(AnnouncementService.class);
        mvc = MockMvcBuilders.standaloneSetup(
                        new AnnouncementAdminController(service),
                        new MerchantAnnouncementController(service),
                        new PartnerAnnouncementController(service))
                .addInterceptors(new PermissionInterceptor(new ObjectMapper(), null))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    @Test
    void adminFiveEndpointsSucceedWithClaimsOperator() throws Exception {
        SecurityContext.set(platformClaims(ADMIN_CODES));
        when(service.page(any(), any(), any(), any(), any(Integer.class), any(Integer.class)))
                .thenReturn(PageResult.of(List.of(po("AN1", "DRAFT", "PLATFORM", null)), 1, false));
        when(service.detail("AN1")).thenReturn(po("AN1", "DRAFT", "PLATFORM", null));
        when(service.save(any())).thenReturn(po("AN9", "DRAFT", "MCH", "T1"));
        when(service.publish(any(), any(), any())).thenReturn(po("AN1", "PUBLISHED", "PLATFORM", null));
        when(service.offline(any(), any())).thenReturn(po("AN1", "EXPIRED", "PLATFORM", null));

        mvc.perform(get("/v1/admin/govern/announcements").param("scope", "MCH"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list[0].annNo").value("AN1"))
                .andExpect(jsonPath("$.data.total").value(1));

        mvc.perform(get("/v1/admin/govern/announcements/detail").param("ann_no", "AN1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.annNo").value("AN1"))
                .andExpect(jsonPath("$.data.createdBy").value("U0"));

        mvc.perform(post("/v1/admin/govern/announcements")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scope\":\"MCH\",\"tenant_id\":\"T1\",\"title\":\"通知\","
                                + "\"content_ref\":\"notice/1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
        ArgumentCaptor<AnnouncementService.AnnouncementCommand> command =
                ArgumentCaptor.forClass(AnnouncementService.AnnouncementCommand.class);
        verify(service).save(command.capture());
        // 操作人只来自令牌；管理端可为公告指定定向租户。
        assertThat(command.getValue().operator()).isEqualTo("U0");
        assertThat(command.getValue().tenantId()).isEqualTo("T1");

        mvc.perform(post("/v1/admin/govern/announcements/publish")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ann_no\":\"AN1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));

        mvc.perform(post("/v1/admin/govern/announcements/offline")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ann_no\":\"AN1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("EXPIRED"));
    }

    @Test
    void everyAdminEndpointReturns403WhenItsOwnCodeIsMissing() throws Exception {
        stubsForSuccess();
        List<MockHttpServletRequestBuilder> requests = adminRequests();
        for (int i = 0; i < requests.size(); i++) {
            String missing = ADMIN_CODES.get(i);
            List<String> granted = ADMIN_CODES.stream().filter(code -> !code.equals(missing)).toList();
            SecurityContext.set(platformClaims(granted));
            mvc.perform(requests.get(i))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("70300001"));
        }
    }

    @Test
    void merchantTokenIsRejectedOnAdminEndpointsEvenWithCodes() throws Exception {
        stubsForSuccess();
        SecurityContext.set(merchantClaims("t1", ADMIN_CODES));
        for (MockHttpServletRequestBuilder request : adminRequests()) {
            mvc.perform(request)
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("70300001"))
                    .andExpect(jsonPath("$.message").value("无该功能权限"));
        }
    }

    @Test
    void merchantEndpointUsesClaimsTenantAndHidesGovernanceFields() throws Exception {
        SecurityContext.set(merchantClaims("t1", List.of("mch.announcement.read")));
        AnnouncementPO row = po("AN1", "PUBLISHED", "PLATFORM", null);
        row.createdBy = "U0";
        row.updatedBy = "U0";
        row.tenantId = "T1";
        when(service.visible("MCH", "t1")).thenReturn(List.of(row));

        mvc.perform(get("/v1/mch/announcements"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].annNo").value("AN1"))
                .andExpect(jsonPath("$.data[0].title").value("通知"))
                .andExpect(jsonPath("$.data[0].scope").value("PLATFORM"))
                .andExpect(jsonPath("$.data[0].createdBy").doesNotExist())
                .andExpect(jsonPath("$.data[0].tenantId").doesNotExist())
                .andExpect(jsonPath("$.data[0].status").doesNotExist());
        verify(service).visible("MCH", "t1");
    }

    @Test
    void merchantEndpointRejectsMissingCodeAndForeignScope() throws Exception {
        when(service.visible(any(), any())).thenReturn(List.of());
        SecurityContext.set(merchantClaims("t1", List.of()));
        mvc.perform(get("/v1/mch/announcements"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("70300001"));

        SecurityContext.set(platformClaims(List.of("mch.announcement.read")));
        mvc.perform(get("/v1/mch/announcements"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("70300001"))
                .andExpect(jsonPath("$.message").value("无该功能权限"));

        SecurityContext.set(partnerClaims("t2", List.of("mch.announcement.read")));
        mvc.perform(get("/v1/mch/announcements"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("70300001"));
    }

    @Test
    void partnerEndpointUsesClaimsTenant() throws Exception {
        SecurityContext.set(partnerClaims("t2", List.of("sp.announcement.read")));
        when(service.visible("SP", "t2")).thenReturn(List.of(po("AN2", "PUBLISHED", "SP", null)));

        mvc.perform(get("/v1/partner/announcements"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].annNo").value("AN2"));
        verify(service).visible("SP", "t2");

        SecurityContext.set(partnerClaims("t2", List.of()));
        mvc.perform(get("/v1/partner/announcements"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("70300001"));

        SecurityContext.set(merchantClaims("t1", List.of("sp.announcement.read")));
        mvc.perform(get("/v1/partner/announcements"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("70300001"));
    }

    @Test
    void detail404AndPublish409MapToErrorCodes() throws Exception {
        SecurityContext.set(platformClaims(ADMIN_CODES));
        when(service.detail("AN404")).thenThrow(new BizException(CommonErrorCode.RESOURCE_NOT_FOUND));
        mvc.perform(get("/v1/admin/govern/announcements/detail").param("ann_no", "AN404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("70300002"));

        when(service.publish(any(), any(), any())).thenThrow(new BizException(
                CommonErrorCode.ILLEGAL_STATE_TRANSITION, "只有草稿可发布"));
        mvc.perform(post("/v1/admin/govern/announcements/publish")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ann_no\":\"AN1\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("10500002"));
    }

    private void stubsForSuccess() {
        when(service.page(any(), any(), any(), any(), any(Integer.class), any(Integer.class)))
                .thenReturn(PageResult.of(List.of(po("AN1", "DRAFT", "PLATFORM", null)), 1, false));
        when(service.detail(any())).thenReturn(po("AN1", "DRAFT", "PLATFORM", null));
        when(service.save(any())).thenReturn(po("AN9", "DRAFT", "MCH", "T1"));
        when(service.publish(any(), any(), any())).thenReturn(po("AN1", "PUBLISHED", "PLATFORM", null));
        when(service.offline(any(), any())).thenReturn(po("AN1", "EXPIRED", "PLATFORM", null));
    }

    private static List<MockHttpServletRequestBuilder> adminRequests() {
        return List.of(
                get("/v1/admin/govern/announcements"),
                get("/v1/admin/govern/announcements/detail").param("ann_no", "AN1"),
                post("/v1/admin/govern/announcements")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"),
                post("/v1/admin/govern/announcements/publish")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ann_no\":\"AN1\"}"),
                post("/v1/admin/govern/announcements/offline")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ann_no\":\"AN1\"}"));
    }

    private static AnnouncementPO po(String annNo, String status, String scope, String tenantId) {
        AnnouncementPO po = new AnnouncementPO();
        po.id = 1L;
        po.version = 0;
        po.annNo = annNo;
        po.status = status;
        po.scope = scope;
        po.tenantId = tenantId;
        po.title = "通知";
        po.publishAt = LocalDateTime.of(2026, 12, 6, 10, 0);
        po.createdBy = "U0";
        po.createdAt = LocalDateTime.of(2026, 12, 6, 9, 0);
        po.updatedAt = po.createdAt;
        po.traceId = "tr_test";
        return po;
    }

    private static TokenClaims platformClaims(List<String> permissions) {
        return new TokenClaims("U0", "0", null, List.of("ADMIN"), permissions,
                DataScope.PLATFORM, "ADMIN", "normal", 0L, Long.MAX_VALUE, 1,
                "S0", false, false);
    }

    private static TokenClaims merchantClaims(String tenantId, List<String> permissions) {
        return new TokenClaims("U1", tenantId, "SP1", List.of("MCH_ADMIN"), permissions,
                DataScope.MERCHANT, "MCH", "normal", 0L, Long.MAX_VALUE, 1,
                "S1", false, false);
    }

    private static TokenClaims partnerClaims(String tenantId, List<String> permissions) {
        return new TokenClaims("U2", tenantId, null, List.of("SP_ADMIN"), permissions,
                DataScope.SERVICE_PROVIDER, "SP", "normal", 0L, Long.MAX_VALUE, 1,
                "S2", false, false);
    }
}
