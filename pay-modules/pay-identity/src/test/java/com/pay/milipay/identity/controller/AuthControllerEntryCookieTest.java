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
import com.pay.milipay.contracts.identity.Entry;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.contracts.identity.TenantLeaseStore;
import com.pay.milipay.contracts.identity.TokenVersionStore;
import com.pay.milipay.identity.controller.merchant.AuthController;
import com.pay.milipay.identity.service.SmsAuthService;
import com.pay.milipay.identity.service.impl.HmacTokenServiceImpl;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * F15 G3：login 按 entry 下发对应入口 Cookie，且只下发该入口一枚；
 * 四端共享 Cookie Jar 时不会互相覆盖或串用。
 */
class AuthControllerEntryCookieTest {

    static Stream<Arguments> entries() {
        return Stream.of(Entry.values()).map(entry -> Arguments.of(entry));
    }

    @ParameterizedTest(name = "login({0}) 只下发 POS_{0}_SID")
    @MethodSource("entries")
    void loginIssuesExactlyTheOwnEntryCookie(Entry entry) throws Exception {
        IdentityApi identity = mock(IdentityApi.class);
        when(identity.authenticate(any(), any(), any(), any(), any(), any())).thenReturn(new AuthUser(
                "U0001", "0", "PLATFORM", "0", "admin", List.of("ADMIN"),
                List.of("trade.order.read"), false));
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
                                + "\"password\":\"ChangeMe123!\",\"entry\":\"" + entry.name() + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.entry").value(entry.name()))
                .andReturn();

        MockHttpServletResponse response = result.getResponse();
        List<String> setCookies = response.getHeaders("Set-Cookie").stream().toList();
        assertThat(setCookies).hasSize(1);
        String cookie = setCookies.get(0);
        assertThat(cookie).startsWith(entry.cookieName() + "=");
        assertThat(cookie).contains("HttpOnly").contains("SameSite=Lax").contains("Max-Age=1800");
        for (Entry other : Entry.values()) {
            if (other != entry) {
                assertThat(cookie).as("不能夹杂他端 Cookie 名").doesNotContain(other.cookieName());
            }
        }
        // 令牌入口与 Cookie 名必须自洽，否则过滤器下一跳就会 401。
        assertThat(entry.cookieName()).isEqualTo("POS_" + entry.name() + "_SID");
    }
}
