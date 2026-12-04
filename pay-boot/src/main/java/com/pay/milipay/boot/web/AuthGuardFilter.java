package com.pay.milipay.boot.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.boot.security.ViewAsState;
import com.pay.milipay.boot.security.TokenResult;
import com.pay.milipay.boot.security.HmacTokenService;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.error.ErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.IdentityApi;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 管理端入口令牌闸（P1-11）。
 *
 * <p>六步校验顺序在 {@link HmacTokenService} 内固定；本过滤器额外处理：
 * Cookie → 内部 Bearer 的载体转换、view-as 只读限制、审计留痕、401/403 统一信封。</p>
 */
@Component
@Order(2)
public class AuthGuardFilter extends OncePerRequestFilter {

    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");
    private static final String[] COOKIE_NAMES = {
            "POS_MGMT_SID", "POS_PARTNER_SID", "POS_MCH_SID", "POS_DM_SID"
    };

    private final ObjectMapper objectMapper;
    private final HmacTokenService tokenService;
    private final Environment environment;
    private final ObjectProvider<IdentityApi> identityApiProvider;
    private final ViewAsState viewAsState;

    public AuthGuardFilter(ObjectMapper objectMapper, HmacTokenService tokenService,
                           Environment environment, ObjectProvider<IdentityApi> identityApiProvider,
                           ViewAsState viewAsState) {
        this.objectMapper = objectMapper;
        this.tokenService = tokenService;
        this.environment = environment;
        this.identityApiProvider = identityApiProvider;
        this.viewAsState = viewAsState;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        boolean guarded = path.startsWith("/v1/account/") || path.startsWith("/v1/admin/")
                || path.startsWith("/v1/mch/") || path.startsWith("/v1/partner/")
                || path.equals("/v1/auth/logout") || path.equals("/v1/auth/refresh")
                || path.equals("/v1/auth/password");
        if (!guarded) {
            filterChain.doFilter(request, response);
            return;
        }
        try {
            String token = resolveToken(request);
            if (token == null && "/v1/account/me".equals(path)
                    && environment.acceptsProfiles(Profiles.of("local", "dev", "test"))) {
                // F15 G2 未确认前，仅 local/dev/test 提供 /me mock；生产必须走真令牌。
                filterChain.doFilter(request, response);
                return;
            }
            TokenResult result = tokenService.validate(token);
            if (!result.valid()) {
                writeError(response, result.errorCode(), httpStatus(result.errorCode()));
                return;
            }
            TokenClaims claims = result.claims();
            // 令牌签名有效不代表会话仍有效：登出/踢下线必须在服务端会话层再拦一次。
            IdentityApi identityApi = identityApiProvider.getIfAvailable();
            if (identityApi != null && claims.sessionId() != null
                    && !identityApi.sessionActive(claims.sessionId())) {
                writeError(response, CommonErrorCode.AUTH_INVALID, HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            // 首登强制改密：除改密/登出外一律拒绝，避免“先用后改”。
            if (claims.pwdMustChange()
                    && !"/v1/auth/password".equals(path) && !"/v1/auth/logout".equals(path)) {
                writeError(response, CommonErrorCode.NO_PERMISSION,
                        HttpServletResponse.SC_FORBIDDEN, "首次登录必须修改密码");
                return;
            }
            SecurityContext.set(claims);
            MDC.put("tenant_id", claims.tenantId());
            MDC.put("user_id", claims.accountId());

            // 只看模式：进入后任何写方法一律 403；GET 放行但数据域按目标租户展示（后续模块实现）。
            if (viewAsState.active(claims.sessionId()) && !isReadMethod(request.getMethod())
                    && !"/v1/admin/view-as".equals(path)) {
                AUDIT.info("action=VIEW_AS_WRITE_DENIED actor={} target={} path={}",
                        claims.accountId(), viewAsState.target(claims.sessionId()), path);
                writeError(response, CommonErrorCode.READONLY_WRITE_REJECTED,
                        HttpServletResponse.SC_FORBIDDEN);
                return;
            }
            String viewAs = request.getHeader("X-View-As");
            if (viewAs != null && !viewAs.isBlank()) {
                if (!isReadMethod(request.getMethod())) {
                    AUDIT.info("action=VIEW_AS_WRITE_DENIED actor={} target={} path={}",
                            claims.accountId(), viewAs, path);
                    writeError(response, CommonErrorCode.READONLY_WRITE_REJECTED,
                            HttpServletResponse.SC_FORBIDDEN);
                    return;
                }
                AUDIT.info("action=VIEW_AS_ENTER actor={} target={} path={}",
                        claims.accountId(), viewAs, path);
            }
            filterChain.doFilter(request, response);
        } finally {
            SecurityContext.clear();
            MDC.remove("tenant_id");
            MDC.remove("user_id");
        }
    }

    private String resolveToken(HttpServletRequest request) {
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.startsWith("Bearer ")) {
            return authorization.substring("Bearer ".length()).trim();
        }
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            for (String name : COOKIE_NAMES) {
                if (name.equals(cookie.getName())) {
                    return Optional.ofNullable(cookie.getValue()).orElse("").trim();
                }
            }
        }
        return null;
    }

    private boolean isReadMethod(String method) {
        return "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method)
                || "OPTIONS".equalsIgnoreCase(method);
    }

    private int httpStatus(ErrorCode code) {
        if (code == CommonErrorCode.TENANT_SUSPENDED) {
            return HttpServletResponse.SC_FORBIDDEN;
        }
        return HttpServletResponse.SC_UNAUTHORIZED;
    }

    private void writeError(HttpServletResponse response, ErrorCode code, int status) throws IOException {
        writeError(response, code, status, code.message());
    }

    private void writeError(HttpServletResponse response, ErrorCode code, int status, String message) throws IOException {
        ApiError body = ApiError.of(code, message, TraceContext.requestId(), TraceContext.traceId());
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
