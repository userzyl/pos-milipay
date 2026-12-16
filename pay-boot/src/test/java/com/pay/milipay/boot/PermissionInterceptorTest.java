package com.pay.milipay.boot;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.boot.security.PermissionInterceptor;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.isolation.context.DataScope;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

/**
 * F-02：权限码拦截器。改前失败：无任何校验，缺码令牌也能进管理接口。
 */
class PermissionInterceptorTest {

    private final PermissionInterceptor interceptor = new PermissionInterceptor(new ObjectMapper(), null);

    static class Dummy {
        @RequirePermission("finance.adjust.create")
        public void guarded() {
        }

        public void open() {
        }
    }

    private TokenClaims claims(List<String> permissions) {
        return new TokenClaims("U1", "0", "0", List.of("ADMIN"), permissions,
                DataScope.PLATFORM, "MGMT", "normal", 0L, Long.MAX_VALUE, 1, "S1", false, false);
    }

    private HandlerMethod handler(String name) throws Exception {
        return new HandlerMethod(new Dummy(), Dummy.class.getMethod(name));
    }

    @AfterEach
    void clear() {
        SecurityContext.clear();
    }

    @Test
    void missing_permission_is_forbidden() throws Exception {
        SecurityContext.set(claims(List.of("trade.order.read")));
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(new MockHttpServletRequest(), response, handler("guarded"));

        assertThat(allowed).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void matching_permission_is_allowed() throws Exception {
        SecurityContext.set(claims(List.of("finance.adjust.create")));
        MockHttpServletResponse response = new MockHttpServletResponse();

        boolean allowed = interceptor.preHandle(new MockHttpServletRequest(), response, handler("guarded"));

        assertThat(allowed).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void unannotated_non_admin_endpoint_is_not_blocked() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/pay/unified");

        boolean allowed = interceptor.preHandle(request, response, handler("open"));

        assertThat(allowed).isTrue();
    }

    @Test
    void unannotated_admin_endpoint_is_forbidden_fail_closed() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1/admin/risk/holds");

        boolean allowed = interceptor.preHandle(request, response, handler("open"));

        assertThat(allowed).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
    }
}
