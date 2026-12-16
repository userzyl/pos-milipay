package com.pay.milipay.boot;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.boot.security.PermissionInterceptor;
import com.pay.milipay.channel.controller.partner.PartnerSourceController;
import com.pay.milipay.channel.service.ChannelAdminService;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.merchant.controller.partner.PartnerMerchantController;
import com.pay.milipay.merchant.service.MerchantAdminService;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * P2-14 B3a P2-5：10 个既有 partner 接口 + 7 个动作接口的 HTTP 成功路径与权限 403。
 * 服务层 mock，只验证控制器取令牌 tenant/spNo、路径/方法/权限码接线。
 */
class PartnerEndpointsTest {

    private MerchantAdminService merchantService;
    private ChannelAdminService channelService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        merchantService = mock(MerchantAdminService.class);
        channelService = mock(ChannelAdminService.class);
        mvc = MockMvcBuilders.standaloneSetup(
                        new PartnerMerchantController(merchantService),
                        new PartnerSourceController(channelService))
                .addInterceptors(new PermissionInterceptor(new ObjectMapper(), null))
                .build();
    }

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    @Test
    void originalTenPartnerEndpointsUseTokenTenantAndSpNo() throws Exception {
        SecurityContext.set(claims(List.of(
                "sp.merchant.read", "sp.merchant.detail", "sp.merchant.apply",
                "sp.source.read", "sp.source.detail", "sp.agent.read",
                "sp.agent.create", "sp.agent.status",
                "sp.profile.self.read", "sp.profile.update")));

        mvc.perform(get("/v1/partner/merchants")).andExpect(status().isOk());
        verify(merchantService).partnerMerchants("T1", "SP1", null, null, 1, 20);

        mvc.perform(get("/v1/partner/merchants/detail").param("mch_no", "M1"))
                .andExpect(status().isOk());
        verify(merchantService).partnerMerchant("T1", "SP1", "M1");

        mvc.perform(post("/v1/partner/merchants/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mchNo\":\"M1\",\"spNo\":\"SP_EVIL\",\"channelCode\":\"WXPAY\","
                                + "\"sourceNo\":\"SRC1\",\"categoryCode\":\"C1\",\"mchName\":\"商户\","
                                + "\"contractType\":\"INDIRECT\"}"))
                .andExpect(status().isOk());
        verify(merchantService).partnerApply(any(), any(), any());

        mvc.perform(get("/v1/partner/profile")).andExpect(status().isOk());
        verify(merchantService).partnerProfile("T1", "SP1");

        mvc.perform(post("/v1/partner/profile")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"spName\":\"新名\"}"))
                .andExpect(status().isOk());
        verify(merchantService).partnerUpdateProfile(any(), any(), any());

        mvc.perform(get("/v1/partner/agents")).andExpect(status().isOk());
        verify(merchantService).partnerAgents("T1", "SP1", 1, 20);

        mvc.perform(post("/v1/partner/agents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"parentNo\":\"SP1\",\"childNo\":\"A1\",\"level\":2}"))
                .andExpect(status().isOk());
        verify(merchantService).partnerCreateAgent(any(), any(), any());

        mvc.perform(post("/v1/partner/agents/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"relationNo\":\"AR1\",\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk());
        verify(merchantService).partnerAgentStatus("T1", "SP1", "AR1", "DISABLED");

        mvc.perform(get("/v1/partner/sources")).andExpect(status().isOk());
        verify(channelService).sourcesByOwner("T1");

        mvc.perform(get("/v1/partner/sources/detail").param("source_no", "SRC1"))
                .andExpect(status().isOk());
        verify(channelService).sourceForOwner("T1", "SRC1");
    }

    @Test
    void newPartnerActionsUseTokenTenantAndSpNo() throws Exception {
        SecurityContext.set(claims(List.of(
                "sp.merchant.review", "sp.merchant.change", "sp.promoter.read",
                "sp.promoter.create", "sp.promoter.status", "sp.promoter.relation.read",
                "sp.profile.submit")));

        mvc.perform(post("/v1/partner/merchants/review")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applyNo\":\"AP1\",\"decision\":\"APPROVE\"}"))
                .andExpect(status().isOk());
        verify(merchantService).partnerReviewApplyment("T1", "SP1", "U1", "AP1", "APPROVE", null);

        mvc.perform(post("/v1/partner/merchants/change")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mchNo\":\"M1\",\"changeType\":\"RATE\",\"materialDocRef\":\"DOC1\"}"))
                .andExpect(status().isOk());
        verify(merchantService).partnerChangeMerchant("T1", "SP1", "U1", "M1", "RATE", "DOC1", null);

        mvc.perform(get("/v1/partner/promoters")).andExpect(status().isOk());
        verify(merchantService).partnerPromoters("T1", "SP1", 1, 20);

        mvc.perform(post("/v1/partner/promoters")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"张三\"}"))
                .andExpect(status().isOk());
        verify(merchantService).partnerCreatePromoter("T1", "SP1", "张三");

        mvc.perform(post("/v1/partner/promoters/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"promoterNo\":\"PR1\",\"status\":\"DISABLED\"}"))
                .andExpect(status().isOk());
        verify(merchantService).partnerPromoterStatus("T1", "SP1", "PR1", "DISABLED");

        mvc.perform(get("/v1/partner/promoters/relations")).andExpect(status().isOk());
        verify(merchantService).partnerPromoterRelations("T1", "SP1", null, 1, 20);

        mvc.perform(post("/v1/partner/profile/submit")).andExpect(status().isOk());
        verify(merchantService).partnerSubmitProfile("T1", "SP1");
    }

    @Test
    void everyPartnerEndpointReturns403WithoutPermission() throws Exception {
        SecurityContext.set(claims(List.of()));
        List<MockHttpServletRequestBuilder> requests = List.of(
                get("/v1/partner/merchants"),
                get("/v1/partner/merchants/detail").param("mch_no", "M1"),
                json(post("/v1/partner/merchants/apply")),
                json(post("/v1/partner/merchants/review")),
                json(post("/v1/partner/merchants/change")),
                get("/v1/partner/sources"),
                get("/v1/partner/sources/detail").param("source_no", "SRC1"),
                get("/v1/partner/agents"),
                json(post("/v1/partner/agents")),
                json(post("/v1/partner/agents/status")),
                get("/v1/partner/promoters"),
                json(post("/v1/partner/promoters")),
                json(post("/v1/partner/promoters/status")),
                get("/v1/partner/promoters/relations"),
                get("/v1/partner/profile"),
                json(post("/v1/partner/profile")),
                post("/v1/partner/profile/submit"));
        for (MockHttpServletRequestBuilder request : requests) {
            mvc.perform(request).andExpect(status().isForbidden());
        }
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder builder) {
        return builder.contentType(MediaType.APPLICATION_JSON).content("{}");
    }

    private static TokenClaims claims(List<String> permissions) {
        return new TokenClaims("U1", "T1", "SP1", List.of("SP_ADMIN"), permissions,
                DataScope.SERVICE_PROVIDER, "MGMT", "normal", 0L, Long.MAX_VALUE, 1,
                "S1", false, false);
    }
}
