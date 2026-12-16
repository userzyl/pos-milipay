package com.pay.milipay.access.filter;

import com.pay.milipay.isolation.context.PlatformRole;
import com.pay.milipay.isolation.context.TenantContext;
import com.pay.milipay.isolation.context.TenantPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * SEC-01：公网入口在拿到租户声明前的租户上下文兜底（登录/回调/沙箱）。
 *
 * <p>M04：不再统一注入 SYSTEM 主体，改为受限角色：</p>
 * <ul>
 *   <li>{@code /v1/auth/} → {@link PlatformRole#AUTH_PRELOGIN}，只能访问登录相关表；</li>
 *   <li>{@code /v1/callback/} → {@link PlatformRole#CALLBACK}，只能写回调记录并做受控 pay_no 反查；</li>
 *   <li>{@code /v1/helper/} → <b>不注入任何主体</b>，生产环境端点自行拒绝。</li>
 * </ul>
 *
 * <p>真实租户主体由 {@link AuthGuardFilter} / OpenApi 签名过滤器覆盖。</p>
 */
@Component
@Order(1)
public class TenantContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        TenantPrincipal principal;
        if (path.startsWith("/v1/auth/")) {
            principal = TenantPrincipal.platform(PlatformRole.AUTH_PRELOGIN, "AUTH_PRELOGIN");
        } else if (path.startsWith("/v1/callback/")) {
            principal = TenantPrincipal.platform(PlatformRole.CALLBACK, "CALLBACK");
        } else {
            // /v1/helper/ 与普通请求：不注入平台主体
            filterChain.doFilter(request, response);
            return;
        }
        TenantContext.set(principal);
        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
