package com.pay.milipay.identity.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.contracts.identity.AuthUser;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.contracts.identity.TenantLeaseStore;
import com.pay.milipay.contracts.identity.TokenVersionStore;
import com.pay.milipay.identity.controller.merchant.AuthController;
import com.pay.milipay.identity.service.SmsAuthService;
import com.pay.milipay.identity.service.impl.HmacTokenServiceImpl;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** B6A-P1-1 回归门禁：全量 ADMIN 登录 Cookie 必须小于浏览器 4KB 上限。 */
class AuthCookieSizeTest {

    private static final int BROWSER_COOKIE_LIMIT = 4096;

    @Test
    void adminLoginCookieStaysUnderBrowserLimitAndCarriesNoPermissionCodes() throws Exception {
        List<String> permissions = new ArrayList<>();
        for (int i = 0; i < 247; i++) {
            permissions.add("perm.code." + i);
        }
        IdentityApi identity = mock(IdentityApi.class);
        when(identity.authenticate(any(), any(), any(), any(), any(), any())).thenReturn(new AuthUser(
                "U0001", "0", "PLATFORM", "0", "admin", List.of("ADMIN"), permissions, false));
        when(identity.tokenVersion("U0001")).thenReturn(1);
        TokenVersionStore versions = mock(TokenVersionStore.class);
        when(versions.currentVersion(any())).thenReturn(1);
        TenantLeaseStore leases = mock(TenantLeaseStore.class);
        HmacTokenServiceImpl tokenService = new HmacTokenServiceImpl(
                new ObjectMapper(), versions, leases, "test-secret");
        AuthController controller = new AuthController(identity, tokenService,
                mock(SmsAuthService.class));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();

        MvcResult result = mvc.perform(post("/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantCode\":\"PLATFORM\",\"account\":\"admin\","
                                + "\"password\":\"ChangeMe123!\",\"entry\":\"MGMT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.permissions.length()").value(247))
                .andReturn();

        MockHttpServletResponse response = result.getResponse();
        String setCookie = response.getHeader("Set-Cookie");
        assertThat(setCookie).isNotNull().startsWith("POS_MGMT_SID=");
        assertThat(setCookie.length())
                .as("Set-Cookie 必须小于浏览器 4KB，否则 cookie jar 丢弃")
                .isLessThan(BROWSER_COOKIE_LIMIT);
        assertThat(setCookie).doesNotContain("perm.code.0").doesNotContain("perm.code.246");

        String token = setCookie.substring(0, setCookie.indexOf(';'))
                .substring("POS_MGMT_SID=".length());
        String payload = new String(Base64.getUrlDecoder().decode(token.split("\\.")[1]),
                StandardCharsets.UTF_8);
        assertThat(payload).doesNotContain("perm.code").contains("\"permissions\":[]");
        assertThat(payload.length()).isLessThan(1024);
    }
}
