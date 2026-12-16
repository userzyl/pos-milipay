package com.pay.milipay.boot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.pay.milipay.boot.security.PermissionInterceptor;
import com.pay.milipay.boot.web.GlobalExceptionHandler;
import com.pay.milipay.channel.controller.admin.ChannelAdminController;
import com.pay.milipay.channel.service.ChannelAdminService;
import com.pay.milipay.channel.service.ChannelAdminService.ChannelView;
import com.pay.milipay.channel.service.CapacityReservationService;
import com.pay.milipay.channel.service.ChannelConfigService;
import com.pay.milipay.channel.service.SourceTabService;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.govern.controller.admin.GovernAdminController;
import com.pay.milipay.govern.repository.model.ApprovalOrderPO;
import com.pay.milipay.govern.repository.model.TenantLifecyclePO;
import com.pay.milipay.govern.service.ApprovalService;
import com.pay.milipay.govern.service.GovernQueryService;
import com.pay.milipay.govern.service.SaasService;
import com.pay.milipay.govern.service.TicketAlertService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.controller.admin.MerchantAdminController;
import com.pay.milipay.merchant.service.MerchantAdminService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * B6B-P2-3：B6b 五个动作端点的 HTTP 契约回归。
 * 覆盖成功、空权限 403、业务冲突 409（码保留 10500002）、不存在 404 同形（70300002）。
 */
class B6bEndpointsTest {

    private static final String[] PERMISSIONS = {
            "channel.channel.status", "sp.profile.review", "merchant.profile.review",
            "gov.approval.write", "saas.tenant.close"};

    private ChannelAdminService channelService;
    private MerchantAdminService merchantService;
    private GovernQueryService governService;
    private ApprovalService approvalService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        channelService = mock(ChannelAdminService.class);
        merchantService = mock(MerchantAdminService.class);
        governService = mock(GovernQueryService.class);
        approvalService = mock(ApprovalService.class);
        // 与生产一致：spring.jackson.property-naming-strategy=SNAKE_CASE（12 §5）。
        ObjectMapper mapper = new ObjectMapper()
                .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        mvc = MockMvcBuilders.standaloneSetup(
                        new ChannelAdminController(channelService, mock(ChannelConfigService.class),
                                mock(SourceTabService.class), mock(CapacityReservationService.class),
                                mock(com.pay.milipay.channel.service.SourceCredentialService.class)),
                        new MerchantAdminController(merchantService),
                        new GovernAdminController(governService, mock(TicketAlertService.class),
                                mock(SaasService.class), approvalService))
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                .addInterceptors(new PermissionInterceptor(mapper, null))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    private TokenClaims claims(String... permissions) {
        return new TokenClaims("U1", "0", "0", List.of("ADMIN"), List.of(permissions),
                DataScope.PLATFORM, "MGMT", "NORMAL", 0L, Long.MAX_VALUE, 1, "S1", false, false);
    }

    private static MockHttpServletRequestBuilder json(String path, String body) {
        return post(path).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String[] requests() {
        return new String[]{
                "/v1/admin/channel/status|{\"channel_code\":\"WXPAY\",\"status\":\"ONLINE\"}",
                "/v1/admin/sp/review|{\"tenant_id\":\"T1\",\"no\":\"SP1\",\"status\":\"ENABLED\"}",
                "/v1/admin/mch/review|{\"tenant_id\":\"T1\",\"no\":\"M1\",\"status\":\"ACTIVE\"}",
                "/v1/admin/govern/approvals/decide|{\"approval_no\":\"AP1\",\"decision\":\"APPROVE\",\"comment\":\"ok\"}",
                "/v1/admin/govern/tenants/close|{\"tenant_id\":\"T1\",\"approval_no\":\"AP1\"}"};
    }

    private void performAll(int expectedStatus, int expectedCode) throws Exception {
        for (String entry : requests()) {
            String[] parts = entry.split("\\|", 2);
            var result = mvc.perform(json(parts[0], parts[1])).andExpect(status().is(expectedStatus));
            if (expectedCode > 0) {
                result.andExpect(jsonPath("$.code").value(String.valueOf(expectedCode)));
            }
        }
    }

    @Test
    void fiveEndpointsSucceedWithPermissions() throws Exception {
        SecurityContext.set(claims(PERMISSIONS));
        when(channelService.changeChannelStatus("WXPAY", "ONLINE"))
                .thenReturn(new ChannelView(1L, "WXPAY", "微信支付", "WX", "L0", "ONLINE", 1,
                        "DIRECT", true, 1L, 1L, 100, "v1", null, null, "MCH1", "ONLINE"));
        when(merchantService.reviewServiceProvider("T1", "SP1", "ENABLED")).thenReturn(null);
        when(merchantService.reviewMerchant("T1", "M1", "ACTIVE")).thenReturn(null);
        ApprovalOrderPO approval = new ApprovalOrderPO();
        approval.approvalNo = "AP1";
        approval.status = "APPROVED";
        when(approvalService.decide("AP1", "U1", List.of("ADMIN"), "APPROVE", "ok")).thenReturn(approval);
        TenantLifecyclePO tenant = new TenantLifecyclePO();
        tenant.tenantId = "T1";
        tenant.status = "CLOSED";
        when(governService.closeTenant("T1", "AP1", "U1")).thenReturn(tenant);

        performAll(200, 0);

        verify(channelService).changeChannelStatus("WXPAY", "ONLINE");
        verify(merchantService).reviewServiceProvider("T1", "SP1", "ENABLED");
        verify(merchantService).reviewMerchant("T1", "M1", "ACTIVE");
        verify(approvalService).decide("AP1", "U1", List.of("ADMIN"), "APPROVE", "ok");
        verify(governService).closeTenant("T1", "AP1", "U1");
    }

    @Test
    void fiveEndpointsWithEmptyPermissionsAre403() throws Exception {
        SecurityContext.set(claims());
        performAll(403, 0);
    }

    @Test
    void illegalTargetStatusIs409WithBusinessCode() throws Exception {
        SecurityContext.set(claims(PERMISSIONS));
        BizException conflict = new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION, "非法状态");
        when(channelService.changeChannelStatus(any(), any())).thenThrow(conflict);
        when(merchantService.reviewServiceProvider(any(), any(), any())).thenThrow(conflict);
        when(merchantService.reviewMerchant(any(), any(), any())).thenThrow(conflict);
        when(approvalService.decide(any(), any(), any(), any(), any())).thenThrow(conflict);
        when(governService.closeTenant(any(), any(), any())).thenThrow(conflict);

        performAll(409, 10500002);
    }

    @Test
    void missingSubjectIs404SameShape() throws Exception {
        SecurityContext.set(claims(PERMISSIONS));
        BizException missing = new BizException(CommonErrorCode.RESOURCE_NOT_FOUND);
        when(channelService.changeChannelStatus(any(), any())).thenThrow(missing);
        when(merchantService.reviewServiceProvider(any(), any(), any())).thenThrow(missing);
        when(merchantService.reviewMerchant(any(), any(), any())).thenThrow(missing);
        when(approvalService.decide(any(), any(), any(), any(), any())).thenThrow(missing);
        when(governService.closeTenant(any(), any(), any())).thenThrow(missing);

        performAll(404, 70300002);
    }

    @Test
    void missingRequiredFieldsAre400() throws Exception {
        SecurityContext.set(claims(PERMISSIONS));
        mvc.perform(json("/v1/admin/channel/status", "{\"channel_code\":\"WXPAY\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("10100001"));
        mvc.perform(json("/v1/admin/govern/tenants/close", "{\"tenant_id\":\"T1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("10100001"));
    }
}
