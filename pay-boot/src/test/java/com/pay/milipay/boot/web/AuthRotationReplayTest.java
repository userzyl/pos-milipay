package com.pay.milipay.boot.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.access.filter.AuthGuardFilter;
import com.pay.milipay.contracts.identity.AuthUser;
import com.pay.milipay.contracts.identity.Entry;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.contracts.identity.MeView;
import com.pay.milipay.contracts.identity.SessionCommand;
import com.pay.milipay.identity.controller.merchant.AccountMockController;
import com.pay.milipay.identity.controller.merchant.AuthController;
import com.pay.milipay.identity.service.InMemoryTokenState;
import com.pay.milipay.identity.service.SmsAuthService;
import com.pay.milipay.identity.service.ViewAsState;
import com.pay.milipay.identity.service.impl.HmacTokenServiceImpl;
import jakarta.servlet.http.Cookie;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * F15 G1 端到端回归：refresh 轮换服务端会话哈希后，
 * 旧令牌不能再访问 /v1/account/me，也不能再用于 refresh（重放 401 70300005）。
 * F15 G3：入口 Cookie 与路径族绑定的 401 在完整过滤器 + 控制器链路下同样成立。
 */
class AuthRotationReplayTest {

    private static final String ENTRY_HEADER = "X-Entry";
    private static final List<Entry> ENTRIES =
            List.of(Entry.MGMT, Entry.PARTNER, Entry.MCH, Entry.DM);

    /** MCH 保持 U1，避免既有断言无谓改写；其余入口用独立账号证明身份不串。 */
    private static String accountOf(Entry entry) {
        return entry == Entry.MCH ? "U1" : "U-" + entry.name();
    }

    private final Map<String, Session> sessions = new LinkedHashMap<>();
    private IdentityApi identity;
    private MockMvc mvc;

    private record Session(String tokenHash, int tokenVersion, boolean revoked) {
    }

    @BeforeEach
    void setUp() {
        identity = mock(IdentityApi.class);
        when(identity.authenticate(any(), any(), any(), any(), any(), any())).thenAnswer(invocation -> {
            Entry entry = invocation.getArgument(3);
            return new AuthUser(accountOf(entry), "0", "PLATFORM", "0",
                    entry.name().toLowerCase(), List.of("ADMIN"),
                    List.of("trade.order.read"), false);
        });
        when(identity.tokenVersion(anyString())).thenReturn(1);
        when(identity.me(anyString())).thenAnswer(invocation ->
                new MeView(invocation.getArgument(0), "admin", "0", "PLATFORM"));
        when(identity.permissionsOf(anyString(), anyString()))
                .thenReturn(List.of("trade.order.read"));
        doAnswer(invocation -> {
            SessionCommand command = invocation.getArgument(0);
            sessions.put(command.sessionId(), new Session(command.tokenHash(),
                    command.tokenVersion(), false));
            return null;
        }).when(identity).openSession(any());
        when(identity.sessionActive(anyString(), anyString(), anyInt())).thenAnswer(invocation -> {
            Session session = sessions.get(invocation.getArgument(0));
            return session != null && !session.revoked()
                    && session.tokenVersion() == invocation.<Integer>getArgument(2)
                    && session.tokenHash().equals(invocation.getArgument(1));
        });
        doAnswer(invocation -> {
            Session session = sessions.get(invocation.getArgument(0));
            if (session != null) {
                sessions.put(invocation.getArgument(0), new Session(
                        invocation.getArgument(1), session.tokenVersion(), session.revoked()));
            }
            return null;
        }).when(identity).refreshSession(anyString(), anyString(), any());
        doAnswer(invocation -> {
            Session session = sessions.get(invocation.getArgument(0));
            if (session != null) {
                sessions.put(invocation.getArgument(0),
                        new Session(session.tokenHash(), session.tokenVersion(), true));
            }
            return null;
        }).when(identity).revokeSession(anyString(), anyString());

        @SuppressWarnings("unchecked")
        ObjectProvider<IdentityApi> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(identity);

        InMemoryTokenState state = new InMemoryTokenState();
        // 四个入口账号的令牌版本都必须与 IdentityApi.tokenVersion 一致，否则第 3 步就 401。
        for (Entry entry : ENTRIES) {
            state.bumpVersion(accountOf(entry));
        }
        HmacTokenServiceImpl tokenService = new HmacTokenServiceImpl(
                new ObjectMapper(), state, state, "test-secret");
        ViewAsState viewAs = mock(ViewAsState.class);
        when(viewAs.active(anyString())).thenReturn(false);
        when(viewAs.target(anyString())).thenReturn(null);

        AuthController auth = new AuthController(identity, tokenService, mock(SmsAuthService.class));
        AccountMockController account = new AccountMockController(provider, viewAs);
        AuthGuardFilter filter = new AuthGuardFilter(new ObjectMapper(), tokenService,
                new MockEnvironment(), provider, viewAs);
        mvc = MockMvcBuilders.standaloneSetup(auth, account).addFilters(filter).build();
    }

    private Cookie login() throws Exception {
        return login("MCH");
    }

    private Cookie login(String entry) throws Exception {
        String body = "{\"tenantCode\":\"PLATFORM\",\"account\":\"admin\","
                + "\"password\":\"ChangeMe123!\",\"entry\":\"" + entry + "\"}";
        MvcResult result = mvc.perform(post("/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cookie = result.getResponse().getCookie("POS_" + entry + "_SID");
        assertThat(cookie).isNotNull();
        assertThat(cookie.getValue()).isNotBlank();
        return cookie;
    }

    @Test
    void rotated_out_token_is_rejected_immediately() throws Exception {
        Cookie oldToken = login();

        mvc.perform(get("/v1/account/me").cookie(oldToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.account.id").value("U1"));

        MvcResult refreshed = mvc.perform(post("/v1/auth/refresh")
                        .cookie(oldToken).header(ENTRY_HEADER, "MCH"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie newToken = refreshed.getResponse().getCookie("POS_MCH_SID");
        assertThat(newToken).isNotNull();
        assertThat(newToken.getValue()).isNotEqualTo(oldToken.getValue());

        // 刷新轮换后旧令牌必须立即失效：最长 30 分钟的有效窗口不允许存在。
        mvc.perform(get("/v1/account/me").cookie(oldToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));
        // 旧令牌重放 refresh 同样 401，不能借 refresh 把自己续回来。
        mvc.perform(post("/v1/auth/refresh").cookie(oldToken).header(ENTRY_HEADER, "MCH"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));

        mvc.perform(get("/v1/account/me").cookie(newToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.account.id").value("U1"));
    }

    @Test
    void logout_revokes_session_and_new_token_stops_working() throws Exception {
        Cookie token = login();
        mvc.perform(post("/v1/auth/logout").cookie(token).header(ENTRY_HEADER, "MCH"))
                .andExpect(status().isOk());
        mvc.perform(get("/v1/account/me").cookie(token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));
    }

    @Test
    void mch_refresh_and_logout_do_not_touch_mgmt_with_shared_cookie_header() throws Exception {
        Cookie mgmt = login("MGMT");
        Cookie mch = login("MCH");

        // 浏览器同主机多端口会把多枚 POS_*_SID 一起带上；声明 MCH 后只续期 MCH。
        MvcResult refreshed = mvc.perform(post("/v1/auth/refresh")
                        .cookie(mgmt, mch).header(ENTRY_HEADER, "MCH"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie mchNew = refreshed.getResponse().getCookie("POS_MCH_SID");
        assertThat(mchNew).isNotNull();
        assertThat(mchNew.getValue()).isNotEqualTo(mch.getValue());
        mvc.perform(get("/v1/account/me").cookie(mch))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));
        mvc.perform(get("/v1/account/me").cookie(mgmt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.account.id").value(accountOf(Entry.MGMT)));

        // 无入口声明时不再按固定顺序猜：401 且任何会话都不被续期。
        mvc.perform(post("/v1/auth/refresh").cookie(mgmt, mchNew))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300004"));
        mvc.perform(get("/v1/account/me").cookie(mgmt)).andExpect(status().isOk());
        mvc.perform(get("/v1/account/me").cookie(mchNew)).andExpect(status().isOk());

        // 登出同样只吊销声明入口 MCH，MGMT 会话保持有效。
        mvc.perform(post("/v1/auth/logout").cookie(mgmt, mchNew).header(ENTRY_HEADER, "MCH"))
                .andExpect(status().isOk());
        mvc.perform(get("/v1/account/me").cookie(mchNew))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));
        mvc.perform(get("/v1/account/me").cookie(mgmt))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.account.id").value(accountOf(Entry.MGMT)));
    }

    @Test
    void refresh_rejects_missing_unknown_or_conflicting_entry_declaration() throws Exception {
        Cookie mgmt = login("MGMT");
        Cookie mch = login("MCH");

        mvc.perform(post("/v1/auth/refresh").cookie(mgmt, mch))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300004"));
        mvc.perform(post("/v1/auth/refresh").cookie(mgmt, mch)
                        .header(ENTRY_HEADER, "UNKNOWN"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));
        mvc.perform(post("/v1/auth/refresh").cookie(mgmt, mch)
                        .header(ENTRY_HEADER, "MCH")
                        .header("Referer", "http://localhost:5173/admin/home"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));
        mvc.perform(post("/v1/auth/refresh").cookie(mgmt, mch).header(ENTRY_HEADER, "DM"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300004"));
        mvc.perform(post("/v1/auth/refresh")
                        .cookie(new Cookie("POS_MGMT_SID", mch.getValue()))
                        .header(ENTRY_HEADER, "MGMT"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));

        // 所有拒绝路径都不得误续期/误吊销：两枚原令牌仍有效。
        mvc.perform(get("/v1/account/me").cookie(mgmt)).andExpect(status().isOk());
        mvc.perform(get("/v1/account/me").cookie(mch)).andExpect(status().isOk());
    }

    @Test
    void refresh_resolves_entry_from_referer_base_for_browser_without_frontend_change() throws Exception {
        Cookie mgmt = login("MGMT");
        Cookie mch = login("MCH");

        MvcResult refreshed = mvc.perform(post("/v1/auth/refresh")
                        .cookie(mgmt, mch)
                        .header("Referer", "http://localhost:5175/mch/refunds"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie mchNew = refreshed.getResponse().getCookie("POS_MCH_SID");
        assertThat(mchNew).isNotNull();
        assertThat(mchNew.getValue()).isNotEqualTo(mch.getValue());
        mvc.perform(get("/v1/account/me").cookie(mch))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));
        mvc.perform(get("/v1/account/me").cookie(mgmt)).andExpect(status().isOk());
    }

    @Test
    void account_me_picks_declared_entry_identity_among_all_four_cookies() throws Exception {
        Cookie mgmt = login("MGMT");
        Cookie partner = login("PARTNER");
        Cookie mch = login("MCH");
        Cookie dm = login("DM");
        Cookie[] all = {mgmt, partner, mch, dm};

        // 四枚 Cookie 并存：X-Entry 必须命中声明入口的账号，而不是 MGMT 首枚。
        for (Entry entry : ENTRIES) {
            mvc.perform(get("/v1/account/me").cookie(all).header(ENTRY_HEADER, entry.name()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.account.id").value(accountOf(entry)))
                    .andExpect(jsonPath("$.data.entry").value(entry.name()));
        }

        mvc.perform(get("/v1/account/me").param("entry", "PARTNER").cookie(all))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.account.id").value(accountOf(Entry.PARTNER)));

        // MCH 页面 Referer：四端 Cookie 并存时也不能串成 MGMT 身份。
        mvc.perform(get("/v1/account/me").cookie(all)
                        .header("Referer", "http://localhost:5175/mch/refunds"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.account.id").value(accountOf(Entry.MCH)))
                .andExpect(jsonPath("$.data.entry").value("MCH"));
    }

    @Test
    void account_me_rejects_ambiguous_declaration_and_keeps_all_sessions() throws Exception {
        Cookie mgmt = login("MGMT");
        Cookie partner = login("PARTNER");
        Cookie mch = login("MCH");
        Cookie dm = login("DM");
        Cookie[] all = {mgmt, partner, mch, dm};

        mvc.perform(get("/v1/account/me").cookie(all))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300004"));
        mvc.perform(get("/v1/account/me").cookie(all).header(ENTRY_HEADER, "UNKNOWN"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));
        mvc.perform(get("/v1/account/me").cookie(all).header(ENTRY_HEADER, "MCH")
                        .header("Referer", "http://localhost:5173/admin/home"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));
        mvc.perform(get("/v1/account/me").cookie(mgmt, partner, mch)
                        .header(ENTRY_HEADER, "DM"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300004"));
        // 错名：POS_MGMT_SID 里装 MCH 令牌。
        mvc.perform(get("/v1/account/me")
                        .cookie(new Cookie("POS_MGMT_SID", mch.getValue()))
                        .header(ENTRY_HEADER, "MGMT"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));

        // 所有拒绝路径都不得误续期/误吊销：四端各自的会话仍有效。
        for (Entry entry : ENTRIES) {
            Cookie own = entry == Entry.MGMT ? mgmt : entry == Entry.PARTNER ? partner
                    : entry == Entry.MCH ? mch : dm;
            mvc.perform(get("/v1/account/me").cookie(own))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.account.id").value(accountOf(entry)));
        }
    }

    @Test
    void password_change_uses_declared_entry_identity_among_all_four_cookies() throws Exception {
        Cookie mgmt = login("MGMT");
        Cookie partner = login("PARTNER");
        Cookie mch = login("MCH");
        Cookie dm = login("DM");
        Cookie[] all = {mgmt, partner, mch, dm};
        String body = "{\"oldPassword\":\"old-pass\",\"newPassword\":\"NewPass123!\"}";

        mvc.perform(post("/v1/auth/password").cookie(all).header(ENTRY_HEADER, "MGMT")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        verify(identity).changePassword(accountOf(Entry.MGMT), "old-pass", "NewPass123!");

        mvc.perform(post("/v1/auth/password").cookie(all).header(ENTRY_HEADER, "MCH")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        verify(identity).changePassword(accountOf(Entry.MCH), "old-pass", "NewPass123!");

        mvc.perform(post("/v1/auth/password").cookie(all)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300004"));
        mvc.perform(post("/v1/auth/password").cookie(all).header(ENTRY_HEADER, "MCH")
                        .header("Referer", "http://localhost:5173/admin/home")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));
        mvc.perform(post("/v1/auth/password")
                        .cookie(new Cookie("POS_MGMT_SID", mch.getValue()))
                        .header(ENTRY_HEADER, "MGMT")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300005"));

        // 只有两次声明正确的请求进入改密逻辑，拒绝路径不得误改任何账号。
        verify(identity, times(2)).changePassword(anyString(), anyString(), anyString());
    }

    @Test
    void foreign_entry_cookie_is_rejected_on_admin_path() throws Exception {
        Cookie mch = login();
        mvc.perform(get("/v1/admin/trade/orders").cookie(mch))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("70300004"));
    }
}
