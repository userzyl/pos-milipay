package com.pay.milipay.boot.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pay.milipay.identity.service.TokenService;
import com.pay.milipay.identity.service.InMemoryTokenState;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.isolation.context.DataScope;
import jakarta.servlet.http.Cookie;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "pay.security.token-secret=test-only-secret")
@AutoConfigureMockMvc
class TokenAuthFilterTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TokenService tokenService;

    @Autowired
    private InMemoryTokenState state;

    private String token() {
        return token(false);
    }

    private String token(boolean pwdMustChange) {
        return token(pwdMustChange, "MCH");
    }

    /** F15 G3：Bearer 令牌入口必须与路径族一致，/v1/admin/** 只能用 MGMT 令牌。 */
    private String token(boolean pwdMustChange, String entry) {
        long now = Instant.now().getEpochSecond();
        return tokenService.issue(new TokenClaims("u1", "M0001", "SP0001",
                List.of("ADMIN"), List.of("trade.order.read"), DataScope.MERCHANT,
                entry, "INDIRECT", now, now + 600, 0, "s1", false, pwdMustChange));
    }

    @Test
    void first_login_must_change_password_before_other_requests() throws Exception {
        mockMvc.perform(get("/v1/account/me").header("Authorization", "Bearer " + token(true)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("70300001"));
        mockMvc.perform(post("/v1/auth/password")
                        .header("Authorization", "Bearer " + token(true))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"old_password\":\"x\",\"new_password\":\"NewPass123!\"}"))
                .andExpect(status().isNotFound());
    }

    @AfterEach
    void reset() {
        state.setLease("M0001", true);
    }

    @Test
    void valid_bearer_is_accepted_and_me_returns_claims() throws Exception {
        mockMvc.perform(get("/v1/account/me").header("Authorization", "Bearer " + token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.account.id").value("u1"))
                .andExpect(jsonPath("$.data.tenant").value("M0001"));
    }

    @Test
    void valid_cookie_is_accepted() throws Exception {
        mockMvc.perform(get("/v1/account/me").cookie(new Cookie("POS_MCH_SID", token())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.account.id").value("u1"));
    }

    @Test
    void invalid_token_is_rejected_with_401() throws Exception {
        mockMvc.perform(get("/v1/account/me").header("Authorization", "Bearer bad-token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));
    }

    @Test
    void view_as_write_is_rejected() throws Exception {
        mockMvc.perform(post("/v1/admin/approval")
                        .header("Authorization", "Bearer " + token(false, "MGMT"))
                        .header("X-View-As", "M0002"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("70300009"));
    }

    @Test
    void suspended_tenant_is_rejected_with_403() throws Exception {
        state.setLease("M0001", false);
        mockMvc.perform(get("/v1/account/me").header("Authorization", "Bearer " + token()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("10200014"));
    }
}
