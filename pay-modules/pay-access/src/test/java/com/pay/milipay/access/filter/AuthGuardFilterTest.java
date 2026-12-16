package com.pay.milipay.access.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.identity.Entry;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.isolation.security.TokenHash;
import com.pay.milipay.isolation.security.TokenResult;
import com.pay.milipay.isolation.security.TokenVerifier;
import com.pay.milipay.isolation.security.ViewAsStore;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * B6A-P1-1：权限码按服务端会话实时回填。
 * F15 G3：四端 Cookie 按路径族绑定，异族 401，多 Cookie 与请求头顺序无关。
 * F15 G1：会话校验必须比对轮换后的令牌哈希与令牌版本。
 */
class AuthGuardFilterTest {

    private static final List<Entry> SESSION_ENTRIES =
            List.of(Entry.MGMT, Entry.PARTNER, Entry.MCH, Entry.DM);

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    // ---------------------------------------------------------------- helpers

    private static TokenClaims claims(Entry entry, String sessionId) {
        return claims(entry, sessionId, "U1");
    }

    private static TokenClaims claims(Entry entry, String sessionId, String accountId) {
        return new TokenClaims(accountId, "0", "0", List.of("ADMIN"), List.of(),
                DataScope.PLATFORM, entry.name(), "DIRECT", 0L, Long.MAX_VALUE, 1,
                sessionId, false, false);
    }

    private static TokenVerifier verifier(Map<String, TokenClaims> tokens) {
        return token -> {
            if (token == null || token.isBlank()) {
                return TokenResult.fail(CommonErrorCode.AUTH_DECLARATION_MISSING);
            }
            TokenClaims matched = tokens.get(token);
            return matched == null ? TokenResult.fail(CommonErrorCode.AUTH_INVALID)
                    : TokenResult.ok(matched);
        };
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<IdentityApi> provider(IdentityApi identity) {
        ObjectProvider<IdentityApi> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(identity);
        return provider;
    }

    private static IdentityApi activeIdentity() {
        IdentityApi identity = mock(IdentityApi.class);
        when(identity.sessionActive(anyString(), anyString(), anyInt())).thenReturn(true);
        when(identity.permissionsOf(anyString(), anyString())).thenReturn(List.of());
        return identity;
    }

    private static AuthGuardFilter filter(Map<String, TokenClaims> tokens, IdentityApi identity) {
        return new AuthGuardFilter(new ObjectMapper(), verifier(tokens),
                new MockEnvironment(), provider(identity), mock(ViewAsStore.class));
    }

    private record Probe(MockHttpServletResponse response, TokenClaims claims) {
    }

    private static Probe run(AuthGuardFilter filter, String method, String path,
                             Cookie... cookies) throws Exception {
        return run(filter, method, path, null, cookies);
    }

    private static Probe run(AuthGuardFilter filter, String method, String path, String bearer,
                             Cookie... cookies) throws Exception {
        Map<String, String> headers = bearer == null
                ? Map.of()
                : Map.of("Authorization", "Bearer " + bearer);
        return runWith(filter, method, path, headers, Map.of(), cookies);
    }

    private static Probe runWith(AuthGuardFilter filter, String method, String path,
                                 Map<String, String> headers, Map<String, String> parameters,
                                 Cookie... cookies) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        if (cookies.length > 0) {
            request.setCookies(cookies);
        }
        headers.forEach(request::addHeader);
        parameters.forEach(request::addParameter);
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<TokenClaims> seen = new AtomicReference<>();
        FilterChain chain = (req, res) -> seen.set(SecurityContext.claims());
        filter.doFilter(request, response, chain);
        return new Probe(response, seen.get());
    }

    private static Map<String, TokenClaims> allEntryTokens() {
        Map<String, TokenClaims> tokens = new LinkedHashMap<>();
        for (Entry entry : SESSION_ENTRIES) {
            tokens.put("tok-" + entry, claims(entry, "S-" + entry, "ACC-" + entry));
        }
        return tokens;
    }

    private static Cookie[] allEntryCookies() {
        return new Cookie[] {
                new Cookie("POS_MGMT_SID", "tok-MGMT"),
                new Cookie("POS_PARTNER_SID", "tok-PARTNER"),
                new Cookie("POS_MCH_SID", "tok-MCH"),
                new Cookie("POS_DM_SID", "tok-DM")
        };
    }

    /** 身份族端点：路径不携带入口信息，四端共用。 */
    private static final List<String> IDENTITY_PATHS = List.of(
            "/v1/account/me", "/v1/account/notifications", "/v1/auth/password");

    private static String methodFor(String path) {
        return "/v1/auth/password".equals(path) ? "POST" : "GET";
    }

    private static JsonNode envelope(MockHttpServletResponse response) throws Exception {
        return new ObjectMapper().readTree(response.getContentAsString());
    }

    // ------------------------------------------------- F15 G3 4×4 acceptance matrix

    static Stream<Arguments> pathFamilies() {
        return Stream.of(
                Arguments.of("/v1/admin/trade/orders", Entry.MGMT),
                Arguments.of("/v1/partner/sources", Entry.PARTNER),
                Arguments.of("/v1/mch/refunds", Entry.MCH),
                Arguments.of("/v1/dm/apps", Entry.DM));
    }

    @ParameterizedTest(name = "{0} 只接受 {1} Cookie")
    @MethodSource("pathFamilies")
    void pathFamilyAcceptsOnlyItsOwnEntryCookie(String path, Entry family) throws Exception {
        Map<String, TokenClaims> tokens = new LinkedHashMap<>();
        for (Entry entry : SESSION_ENTRIES) {
            tokens.put("tok-" + entry, claims(entry, null));
        }
        IdentityApi identity = activeIdentity();
        for (Entry cookieEntry : SESSION_ENTRIES) {
            Probe probe = run(filter(tokens, identity), "GET", path,
                    new Cookie(cookieEntry.cookieName(), "tok-" + cookieEntry));
            if (cookieEntry == family) {
                assertThat(probe.response().getStatus())
                        .as("%s + %s 必须 200", cookieEntry.cookieName(), path).isEqualTo(200);
                assertThat(probe.claims().entry()).isEqualTo(family.name());
            } else {
                assertThat(probe.response().getStatus())
                        .as("%s + %s 必须 401", cookieEntry.cookieName(), path).isEqualTo(401);
                assertThat(probe.claims()).isNull();
                assertThat(envelope(probe.response()).get("code").asText())
                        .isEqualTo(CommonErrorCode.AUTH_DECLARATION_MISSING.code());
            }
        }
    }

    @Test
    void multipleCookiesUsePathCookieNotHeaderOrder() throws Exception {
        Map<String, TokenClaims> tokens = Map.of(
                "tok-mgmt", claims(Entry.MGMT, null, "ACC-MGMT"),
                "tok-mch", claims(Entry.MCH, null, "ACC-MCH"));
        IdentityApi identity = activeIdentity();

        Probe admin1 = run(filter(tokens, identity), "GET", "/v1/admin/trade/orders",
                new Cookie("POS_MCH_SID", "tok-mch"), new Cookie("POS_MGMT_SID", "tok-mgmt"));
        assertThat(admin1.response().getStatus()).isEqualTo(200);
        assertThat(admin1.claims().accountId()).isEqualTo("ACC-MGMT");

        Probe admin2 = run(filter(tokens, identity), "GET", "/v1/admin/trade/orders",
                new Cookie("POS_MGMT_SID", "tok-mgmt"), new Cookie("POS_MCH_SID", "tok-mch"));
        assertThat(admin2.response().getStatus()).isEqualTo(200);
        assertThat(admin2.claims().accountId()).isEqualTo("ACC-MGMT");

        Probe mch = run(filter(tokens, identity), "GET", "/v1/mch/refunds",
                new Cookie("POS_MGMT_SID", "tok-mgmt"), new Cookie("POS_MCH_SID", "tok-mch"));
        assertThat(mch.response().getStatus()).isEqualTo(200);
        assertThat(mch.claims().accountId()).isEqualTo("ACC-MCH");
    }

    @Test
    void foreignCookieOnlyIsRejectedWithSameEnvelopeAsNoCookie() throws Exception {
        Map<String, TokenClaims> tokens = Map.of("tok-mch", claims(Entry.MCH, null));
        IdentityApi identity = activeIdentity();

        Probe noCookie = run(filter(tokens, identity), "GET", "/v1/admin/trade/orders");
        Probe foreign = run(filter(tokens, identity), "GET", "/v1/admin/trade/orders",
                new Cookie("POS_MCH_SID", "tok-mch"));

        assertThat(noCookie.response().getStatus()).isEqualTo(401);
        assertThat(foreign.response().getStatus()).isEqualTo(401);
        assertThat(foreign.response().getContentAsString())
                .isEqualTo(noCookie.response().getContentAsString());
        JsonNode body = envelope(foreign.response());
        assertThat(body.get("code").asText())
                .isEqualTo(CommonErrorCode.AUTH_DECLARATION_MISSING.code());
        assertThat(body.get("message").asText()).isNotBlank();
        assertThat(body.has("traceId")).isTrue();
    }

    @Test
    void cookieCarryingForeignEntryTokenIsRejected() throws Exception {
        Map<String, TokenClaims> tokens = Map.of("tok-partner", claims(Entry.PARTNER, null));

        Probe probe = run(filter(tokens, activeIdentity()), "GET", "/v1/admin/trade/orders",
                new Cookie("POS_MGMT_SID", "tok-partner"));

        assertThat(probe.response().getStatus()).isEqualTo(401);
        assertThat(envelope(probe.response()).get("code").asText())
                .isEqualTo(CommonErrorCode.AUTH_INVALID.code());
        assertThat(probe.claims()).isNull();
    }

    @Test
    void bearerTokenMustMatchPathFamily() throws Exception {
        Map<String, TokenClaims> tokens = Map.of(
                "tok-mgmt", claims(Entry.MGMT, null),
                "tok-partner", claims(Entry.PARTNER, null));

        Probe accepted = run(filter(tokens, activeIdentity()), "GET",
                "/v1/admin/trade/orders", "tok-mgmt");
        assertThat(accepted.response().getStatus()).isEqualTo(200);
        assertThat(accepted.claims().entry()).isEqualTo("MGMT");

        Probe rejected = run(filter(tokens, activeIdentity()), "GET",
                "/v1/admin/trade/orders", "tok-partner");
        assertThat(rejected.response().getStatus()).isEqualTo(401);
        assertThat(envelope(rejected.response()).get("code").asText())
                .isEqualTo(CommonErrorCode.AUTH_INVALID.code());
    }

    // ---------------------------------------- login/refresh/logout 入口归属

    @Test
    void refreshAndLogoutPickOnlyDeclaredEntryCookieAmongAllFour() throws Exception {
        Map<String, TokenClaims> tokens = allEntryTokens();
        for (String path : List.of("/v1/auth/refresh", "/v1/auth/logout")) {
            for (Entry entry : SESSION_ENTRIES) {
                IdentityApi identity = activeIdentity();
                Probe probe = runWith(filter(tokens, identity), "POST", path,
                        Map.of("X-Entry", entry.name()), Map.of(), allEntryCookies());
                assertThat(probe.response().getStatus())
                        .as("%s X-Entry=%s 必须选中自己的 Cookie", path, entry).isEqualTo(200);
                assertThat(probe.claims().entry()).isEqualTo(entry.name());
                assertThat(probe.claims().accountId()).isEqualTo("ACC-" + entry);
                // 会话校验只允许命中声明入口的令牌哈希；取错 Cookie 会在此失败。
                verify(identity).sessionActive("S-" + entry, TokenHash.sha256("tok-" + entry), 1);
            }
        }
    }

    @Test
    void refreshAcceptsEntryQueryParameter() throws Exception {
        Map<String, TokenClaims> tokens = allEntryTokens();
        IdentityApi identity = activeIdentity();
        Probe probe = runWith(filter(tokens, identity), "POST", "/v1/auth/refresh",
                Map.of(), Map.of("entry", "mch"), allEntryCookies());
        assertThat(probe.response().getStatus()).isEqualTo(200);
        assertThat(probe.claims().entry()).isEqualTo("MCH");
        assertThat(probe.claims().accountId()).isEqualTo("ACC-MCH");
        verify(identity).sessionActive("S-MCH", TokenHash.sha256("tok-MCH"), 1);
    }

    @Test
    void refreshAndLogoutResolveEntryFromRefererBaseWithoutFrontendChange() throws Exception {
        Map<String, TokenClaims> tokens = allEntryTokens();
        Map<String, Entry> referers = Map.of(
                "http://localhost:5173/admin/dashboard", Entry.MGMT,
                "http://localhost:5174/partner/home", Entry.PARTNER,
                "http://localhost:5175/mch/refunds", Entry.MCH,
                "http://localhost:5176/dm/apps", Entry.DM);
        for (Map.Entry<String, Entry> sample : referers.entrySet()) {
            for (String path : List.of("/v1/auth/refresh", "/v1/auth/logout")) {
                IdentityApi identity = activeIdentity();
                Probe probe = runWith(filter(tokens, identity), "POST", path,
                        Map.of("Referer", sample.getKey()), Map.of(), allEntryCookies());
                assertThat(probe.response().getStatus())
                        .as("%s Referer=%s 必须 200", path, sample.getKey()).isEqualTo(200);
                assertThat(probe.claims().entry()).isEqualTo(sample.getValue().name());
                verify(identity).sessionActive("S-" + sample.getValue(),
                        TokenHash.sha256("tok-" + sample.getValue()), 1);
            }
        }
    }

    @Test
    void refreshAndLogoutRejectMissingInvalidOrConflictingEntryDeclaration() throws Exception {
        Map<String, TokenClaims> tokens = allEntryTokens();
        for (String path : List.of("/v1/auth/refresh", "/v1/auth/logout")) {
            // 四枚 Cookie 都在但没有入口声明：不再按 MGMT→…→DM 顺序猜。
            Probe missing = run(filter(tokens, activeIdentity()), "POST", path, allEntryCookies());
            assertThat(missing.response().getStatus()).isEqualTo(401);
            assertThat(missing.claims()).isNull();
            assertThat(envelope(missing.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_DECLARATION_MISSING.code());

            Probe invalid = runWith(filter(tokens, activeIdentity()), "POST", path,
                    Map.of("X-Entry", "UNKNOWN"), Map.of(), allEntryCookies());
            assertThat(invalid.response().getStatus()).isEqualTo(401);
            assertThat(envelope(invalid.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_INVALID.code());

            // 显式声明与页面 Referer 指向不同入口：冲突拒绝。
            Probe conflict = runWith(filter(tokens, activeIdentity()), "POST", path,
                    Map.of("X-Entry", "MCH", "Referer", "http://localhost:5173/admin/home"),
                    Map.of(), allEntryCookies());
            assertThat(conflict.response().getStatus()).isEqualTo(401);
            assertThat(envelope(conflict.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_INVALID.code());

            // X-Entry 与 entry 参数互相矛盾：冲突拒绝。
            Probe parameterConflict = runWith(filter(tokens, activeIdentity()), "POST", path,
                    Map.of("X-Entry", "MCH"), Map.of("entry", "MGMT"), allEntryCookies());
            assertThat(parameterConflict.response().getStatus()).isEqualTo(401);
            assertThat(envelope(parameterConflict.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_INVALID.code());
        }
    }

    @Test
    void refreshAndLogoutRejectMissingDeclaredCookieOrForeignToken() throws Exception {
        Map<String, TokenClaims> tokens = allEntryTokens();
        for (String path : List.of("/v1/auth/refresh", "/v1/auth/logout")) {
            // 声明 DM 但只携带其他三端 Cookie：缺失即 401，不回退到已有 Cookie。
            Probe absent = runWith(filter(tokens, activeIdentity()), "POST", path,
                    Map.of("X-Entry", "DM"), Map.of(),
                    new Cookie("POS_MGMT_SID", "tok-MGMT"),
                    new Cookie("POS_PARTNER_SID", "tok-PARTNER"),
                    new Cookie("POS_MCH_SID", "tok-MCH"));
            assertThat(absent.response().getStatus()).isEqualTo(401);
            assertThat(envelope(absent.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_DECLARATION_MISSING.code());

            // 声明的 Cookie 名里装他端令牌：入口与令牌不一致 401。
            Probe renamed = runWith(filter(tokens, activeIdentity()), "POST", path,
                    Map.of("X-Entry", "MGMT"), Map.of(),
                    new Cookie("POS_MGMT_SID", "tok-MCH"));
            assertThat(renamed.response().getStatus()).isEqualTo(401);
            assertThat(envelope(renamed.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_INVALID.code());
        }
    }

    @Test
    void refreshAndLogoutRejectBearerEvenWithEntryDeclaration() throws Exception {
        Map<String, TokenClaims> tokens = allEntryTokens();
        for (String path : List.of("/v1/auth/refresh", "/v1/auth/logout")) {
            Probe bearer = runWith(filter(tokens, activeIdentity()), "POST", path,
                    Map.of("Authorization", "Bearer tok-MCH", "X-Entry", "MCH"),
                    Map.of(), allEntryCookies());
            assertThat(bearer.response().getStatus()).isEqualTo(401);
            assertThat(envelope(bearer.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_INVALID.code());
        }
    }

    // --------------------------- 身份族：多 Cookie 按声明入口收敛（P2-1 扩展）

    @Test
    void identityPathPicksOnlyDeclaredEntryCookieAmongAllFour() throws Exception {
        Map<String, TokenClaims> tokens = allEntryTokens();
        for (String path : IDENTITY_PATHS) {
            for (Entry entry : SESSION_ENTRIES) {
                IdentityApi identity = activeIdentity();
                Probe probe = runWith(filter(tokens, identity), methodFor(path), path,
                        Map.of("X-Entry", entry.name()), Map.of(), allEntryCookies());
                assertThat(probe.response().getStatus())
                        .as("%s X-Entry=%s 必须选中自己的 Cookie", path, entry).isEqualTo(200);
                assertThat(probe.claims().entry()).isEqualTo(entry.name());
                assertThat(probe.claims().accountId()).isEqualTo("ACC-" + entry);
                // 取错 Cookie 会在此处命中其他会话哈希。
                verify(identity).sessionActive("S-" + entry, TokenHash.sha256("tok-" + entry), 1);
            }
        }
    }

    @Test
    void identityPathAcceptsEntryQueryParameterAndRefererDeclaration() throws Exception {
        Map<String, TokenClaims> tokens = allEntryTokens();
        Probe byParameter = runWith(filter(tokens, activeIdentity()), "GET", "/v1/account/me",
                Map.of(), Map.of("entry", "mch"), allEntryCookies());
        assertThat(byParameter.response().getStatus()).isEqualTo(200);
        assertThat(byParameter.claims().accountId()).isEqualTo("ACC-MCH");

        Map<String, Entry> referers = Map.of(
                "http://localhost:5173/admin/dashboard", Entry.MGMT,
                "http://localhost:5174/partner/home", Entry.PARTNER,
                "http://localhost:5175/mch/refunds", Entry.MCH,
                "http://localhost:5176/dm/apps", Entry.DM);
        for (Map.Entry<String, Entry> sample : referers.entrySet()) {
            Probe probe = runWith(filter(tokens, activeIdentity()), "GET", "/v1/account/me",
                    Map.of("Referer", sample.getKey()), Map.of(), allEntryCookies());
            assertThat(probe.response().getStatus())
                    .as("Referer=%s 必须选中对应入口", sample.getKey()).isEqualTo(200);
            assertThat(probe.claims().accountId()).isEqualTo("ACC-" + sample.getValue());
        }
    }

    @Test
    void identityPathRejectsMissingInvalidOrConflictingDeclarationWithMultipleCookies() throws Exception {
        Map<String, TokenClaims> tokens = allEntryTokens();
        for (String path : IDENTITY_PATHS) {
            String method = methodFor(path);
            // 四枚 Cookie 都在但没有入口声明：不得再按 MGMT→…→DM 顺序猜身份。
            Probe missing = runWith(filter(tokens, activeIdentity()), method, path,
                    Map.of(), Map.of(), allEntryCookies());
            assertThat(missing.response().getStatus()).isEqualTo(401);
            assertThat(missing.claims()).isNull();
            assertThat(envelope(missing.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_DECLARATION_MISSING.code());

            Probe invalid = runWith(filter(tokens, activeIdentity()), method, path,
                    Map.of("X-Entry", "UNKNOWN"), Map.of(), allEntryCookies());
            assertThat(invalid.response().getStatus()).isEqualTo(401);
            assertThat(envelope(invalid.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_INVALID.code());

            Probe refererConflict = runWith(filter(tokens, activeIdentity()), method, path,
                    Map.of("X-Entry", "MCH", "Referer", "http://localhost:5173/admin/home"),
                    Map.of(), allEntryCookies());
            assertThat(refererConflict.response().getStatus()).isEqualTo(401);
            assertThat(envelope(refererConflict.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_INVALID.code());

            Probe parameterConflict = runWith(filter(tokens, activeIdentity()), method, path,
                    Map.of("X-Entry", "MCH"), Map.of("entry", "MGMT"), allEntryCookies());
            assertThat(parameterConflict.response().getStatus()).isEqualTo(401);
            assertThat(envelope(parameterConflict.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_INVALID.code());
        }
    }

    @Test
    void identityPathRejectsMissingDeclaredCookieOrForeignToken() throws Exception {
        Map<String, TokenClaims> tokens = allEntryTokens();
        for (String path : IDENTITY_PATHS) {
            String method = methodFor(path);
            // 声明 DM 但只带其他三端 Cookie：缺失即 401，不回退。
            Probe absent = runWith(filter(tokens, activeIdentity()), method, path,
                    Map.of("X-Entry", "DM"), Map.of(),
                    new Cookie("POS_MGMT_SID", "tok-MGMT"),
                    new Cookie("POS_PARTNER_SID", "tok-PARTNER"),
                    new Cookie("POS_MCH_SID", "tok-MCH"));
            assertThat(absent.response().getStatus()).isEqualTo(401);
            assertThat(envelope(absent.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_DECLARATION_MISSING.code());

            // 声明的 Cookie 名里装他端令牌：入口与令牌不一致 401。
            Probe renamed = runWith(filter(tokens, activeIdentity()), method, path,
                    Map.of("X-Entry", "MGMT"), Map.of(),
                    new Cookie("POS_MGMT_SID", "tok-MCH"));
            assertThat(renamed.response().getStatus()).isEqualTo(401);
            assertThat(envelope(renamed.response()).get("code").asText())
                    .isEqualTo(CommonErrorCode.AUTH_INVALID.code());
        }
    }

    @Test
    void identityPathSingleCookieNeedsNoDeclarationButExplicitEntryMustMatch() throws Exception {
        Map<String, TokenClaims> tokens = Map.of(
                "tok-mch", claims(Entry.MCH, null, "ACC-MCH"),
                "tok-dm", claims(Entry.DM, null, "ACC-DM"));

        // 仅一枚入口 Cookie 不存在歧义：兼容既有单 Cookie 客户端，不强制声明。
        Probe legacy = run(filter(tokens, activeIdentity()), "GET", "/v1/account/me",
                new Cookie("POS_MCH_SID", "tok-mch"));
        assertThat(legacy.response().getStatus()).isEqualTo(200);
        assertThat(legacy.claims().accountId()).isEqualTo("ACC-MCH");

        Probe declared = runWith(filter(tokens, activeIdentity()), "GET", "/v1/account/me",
                Map.of("X-Entry", "MCH"), Map.of(), new Cookie("POS_MCH_SID", "tok-mch"));
        assertThat(declared.response().getStatus()).isEqualTo(200);

        // 声明了其他入口：声明的那枚 Cookie 不存在，禁止拿现有 Cookie 顶替。
        Probe absent = runWith(filter(tokens, activeIdentity()), "GET", "/v1/account/me",
                Map.of("X-Entry", "DM"), Map.of(), new Cookie("POS_MCH_SID", "tok-mch"));
        assertThat(absent.response().getStatus()).isEqualTo(401);
        assertThat(envelope(absent.response()).get("code").asText())
                .isEqualTo(CommonErrorCode.AUTH_DECLARATION_MISSING.code());

        Probe invalid = runWith(filter(tokens, activeIdentity()), "GET", "/v1/account/me",
                Map.of("X-Entry", "UNKNOWN"), Map.of(), new Cookie("POS_MCH_SID", "tok-mch"));
        assertThat(invalid.response().getStatus()).isEqualTo(401);
        assertThat(envelope(invalid.response()).get("code").asText())
                .isEqualTo(CommonErrorCode.AUTH_INVALID.code());

        Probe refererMismatch = runWith(filter(tokens, activeIdentity()), "GET", "/v1/account/me",
                Map.of("Referer", "http://localhost:5173/admin/home"), Map.of(),
                new Cookie("POS_MCH_SID", "tok-mch"));
        assertThat(refererMismatch.response().getStatus()).isEqualTo(401);
        assertThat(envelope(refererMismatch.response()).get("code").asText())
                .isEqualTo(CommonErrorCode.AUTH_DECLARATION_MISSING.code());

        // 单枚 Cookie 名与令牌入口不一致：仍拒绝。
        Probe renamed = run(filter(tokens, activeIdentity()), "GET", "/v1/account/me",
                new Cookie("POS_DM_SID", "tok-mch"));
        assertThat(renamed.response().getStatus()).isEqualTo(401);
        assertThat(envelope(renamed.response()).get("code").asText())
                .isEqualTo(CommonErrorCode.AUTH_INVALID.code());
    }

    @Test
    void identityPathBearerMustAgreeWithExplicitDeclaration() throws Exception {
        Map<String, TokenClaims> tokens = allEntryTokens();

        // Bearer 自带入口声明，无 Cookie 歧义；兼容 TokenAuthFilterTest 的既有用法。
        Probe unbound = run(filter(tokens, activeIdentity()), "GET", "/v1/account/me", "tok-MCH");
        assertThat(unbound.response().getStatus()).isEqualTo(200);
        assertThat(unbound.claims().accountId()).isEqualTo("ACC-MCH");

        Probe agreed = runWith(filter(tokens, activeIdentity()), "GET", "/v1/account/me",
                Map.of("Authorization", "Bearer tok-MCH", "X-Entry", "MCH"), Map.of(),
                allEntryCookies());
        assertThat(agreed.response().getStatus()).isEqualTo(200);
        assertThat(agreed.claims().accountId()).isEqualTo("ACC-MCH");

        Probe conflict = runWith(filter(tokens, activeIdentity()), "GET", "/v1/account/me",
                Map.of("Authorization", "Bearer tok-MCH", "X-Entry", "MGMT"), Map.of(),
                allEntryCookies());
        assertThat(conflict.response().getStatus()).isEqualTo(401);
        assertThat(envelope(conflict.response()).get("code").asText())
                .isEqualTo(CommonErrorCode.AUTH_INVALID.code());

        Probe invalid = runWith(filter(tokens, activeIdentity()), "GET", "/v1/account/me",
                Map.of("Authorization", "Bearer tok-MCH", "X-Entry", "UNKNOWN"), Map.of(),
                allEntryCookies());
        assertThat(invalid.response().getStatus()).isEqualTo(401);
        assertThat(envelope(invalid.response()).get("code").asText())
                .isEqualTo(CommonErrorCode.AUTH_INVALID.code());

        Probe refererConflict = runWith(filter(tokens, activeIdentity()), "GET", "/v1/account/me",
                Map.of("Authorization", "Bearer tok-MCH", "Referer", "http://localhost:5173/admin/home"),
                Map.of(), allEntryCookies());
        assertThat(refererConflict.response().getStatus()).isEqualTo(401);
        assertThat(envelope(refererConflict.response()).get("code").asText())
                .isEqualTo(CommonErrorCode.AUTH_INVALID.code());
    }

    @Test
    void localMeWithoutTokenStillFallsThroughToMock() throws Exception {
        MockEnvironment local = new MockEnvironment();
        local.setActiveProfiles("local");
        AuthGuardFilter filter = new AuthGuardFilter(new ObjectMapper(),
                verifier(Map.of()), local, provider(activeIdentity()), mock(ViewAsStore.class));

        Probe probe = run(filter, "GET", "/v1/account/me");

        assertThat(probe.response().getStatus()).isEqualTo(200);
        assertThat(probe.claims()).isNull();
    }

    // ---------------------------------------- F15 G1 session hash/version

    @Test
    void sessionCheckBindsRotatedTokenHashAndVersion() throws Exception {
        TokenClaims claims = new TokenClaims("U1", "0", "0", List.of("ADMIN"), List.of(),
                DataScope.PLATFORM, "MGMT", "DIRECT", 0L, Long.MAX_VALUE, 3,
                "S1", false, false);
        Map<String, TokenClaims> tokens = Map.of("tok-old", claims);

        IdentityApi rotated = mock(IdentityApi.class);
        when(rotated.sessionActive(anyString(), anyString(), anyInt())).thenReturn(false);
        Probe rejected = run(filter(tokens, rotated), "GET", "/v1/admin/trade/orders",
                new Cookie("POS_MGMT_SID", "tok-old"));
        assertThat(rejected.response().getStatus()).isEqualTo(401);
        assertThat(envelope(rejected.response()).get("code").asText())
                .isEqualTo(CommonErrorCode.AUTH_INVALID.code());
        verify(rotated).sessionActive("S1", TokenHash.sha256("tok-old"), 3);

        IdentityApi active = mock(IdentityApi.class);
        when(active.sessionActive("S1", TokenHash.sha256("tok-old"), 3)).thenReturn(true);
        when(active.permissionsOf(anyString(), anyString())).thenReturn(List.of());
        Probe accepted = run(filter(tokens, active), "GET", "/v1/admin/trade/orders",
                new Cookie("POS_MGMT_SID", "tok-old"));
        assertThat(accepted.response().getStatus()).isEqualTo(200);
    }

    @Test
    void permissionsAreReloadedFromSessionNotToken() throws Exception {
        TokenClaims slim = new TokenClaims("U1", "0", "0", List.of("ADMIN"),
                List.of("stale.token.permission"), DataScope.PLATFORM, "MGMT", "DIRECT",
                0L, Long.MAX_VALUE, 1, "S1", false, false);
        IdentityApi identity = mock(IdentityApi.class);
        when(identity.sessionActive(anyString(), anyString(), anyInt())).thenReturn(true);
        when(identity.permissionsOf("0", "U1"))
                .thenReturn(List.of("channel.channel.export", "export.task.read"));

        AuthGuardFilter filter = new AuthGuardFilter(new ObjectMapper(),
                token -> TokenResult.ok(slim), new MockEnvironment(), provider(identity),
                mock(ViewAsStore.class));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/admin/channel/export");
        request.setCookies(new Cookie("POS_MGMT_SID", "token"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<TokenClaims> seen = new AtomicReference<>();
        FilterChain chain = (req, res) -> seen.set(SecurityContext.claims());

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(seen.get().permissions())
                .containsExactly("channel.channel.export", "export.task.read")
                .doesNotContain("stale.token.permission");
        assertThat(SecurityContext.claims()).isNull();
    }

    @Test
    void revokedSessionRejectsEvenWithValidSignature() throws Exception {
        TokenClaims claims = new TokenClaims("U1", "0", "0", List.of("ADMIN"), List.of(),
                DataScope.PLATFORM, "MGMT", "DIRECT", 0L, Long.MAX_VALUE, 1, "S1", false, false);
        IdentityApi identity = mock(IdentityApi.class);
        when(identity.sessionActive(anyString(), anyString(), anyInt())).thenReturn(false);

        AuthGuardFilter filter = new AuthGuardFilter(new ObjectMapper(),
                token -> TokenResult.ok(claims), new MockEnvironment(), provider(identity),
                mock(ViewAsStore.class));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1/admin/export/EX1");
        request.setCookies(new Cookie("POS_MGMT_SID", "token"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> { };

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains(CommonErrorCode.AUTH_INVALID.code());
    }
}
