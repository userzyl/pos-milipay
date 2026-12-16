package com.pay.milipay.boot.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.api.ApiError;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.govern.LogWriteApi;
import com.pay.milipay.contracts.identity.RequirePermission;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.MediaType;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 权限码校验（F-02）：读取 {@link RequirePermission}，与令牌 claims.permissions 比对。
 *
 * <p>只做"这个按钮能不能点"；身份/会话校验仍由 {@code AuthGuardFilter} 负责。
 * 管理面（{@code /v1/admin/**}）采取 fail-closed：方法/类上缺少 {@link RequirePermission}
 * 一律 403。启动时由 {@link PermissionStartupValidator} 全量扫描，缺码直接阻止应用
 * 启动，避免"运行时才发现漏标"（02/06 §4、F-02、P2-8）。</p>
 */
public class PermissionInterceptor implements HandlerInterceptor {

    private static final Logger AUDIT = LoggerFactory.getLogger("AUDIT");

    private final ObjectMapper objectMapper;
    /** S09 接线：越权拒绝写安全事件日志；未装配/写失败降级不阻断 403 链路。 */
    private final LogWriteApi logWriteApi;

    public PermissionInterceptor(ObjectMapper objectMapper, LogWriteApi logWriteApi) {
        this.objectMapper = objectMapper;
        this.logWriteApi = logWriteApi;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        RequirePermission required = AnnotatedElementUtils.findMergedAnnotation(method.getMethod(),
                RequirePermission.class);
        if (required == null) {
            required = AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(),
                    RequirePermission.class);
        }
        if (required == null) {
            // 管理面 fail-closed：缺注解即拒绝，不依赖"启动扫描一定生效"的假设。
            if (isProtectedPath(request)) {
                AUDIT.warn("action=PERMISSION_ANNOTATION_MISSING path={}", request.getRequestURI());
                write403(response, "管理接口未声明权限码");
                return false;
            }
            return true;
        }
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) {
            write403(response, "缺少会话声明");
            return false;
        }
        if (!claims.permissions().contains(required.value())) {
            AUDIT.info("action=PERMISSION_DENIED actor={} permission={} path={}",
                    claims.accountId(), required.value(), request.getRequestURI());
            writeSecurityEvent(claims.accountId(), required.value(), request.getRequestURI());
            write403(response, "缺少权限: " + required.value());
            return false;
        }
        return true;
    }

    /** S09：越权拒绝写安全事件（PERMISSION_DENIED/P2）；契约未装配或写失败静默降级，不改变 403 行为。 */
    private void writeSecurityEvent(String accountId, String permission, String path) {
        if (logWriteApi == null) {
            return;
        }
        try {
            logWriteApi.appendSecurityEventLog(new LogWriteApi.SecurityEventLogEntry(
                    "PERMISSION_DENIED", "P2", accountId, null,
                    "缺少权限 " + permission + " path=" + path, TraceContext.traceId()));
        } catch (Exception e) {
            AUDIT.warn("action=SECURITY_EVENT_WRITE_FAILED reason={}", e.getMessage());
        }
    }

    private static boolean isProtectedPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri != null && (uri.startsWith("/v1/admin/")
                || uri.startsWith("/v1/partner/")
                || uri.startsWith("/v1/mch/")
                || uri.startsWith("/v1/dm/"));
    }

    private void write403(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getOutputStream(),
                ApiError.of(CommonErrorCode.NO_PERMISSION, message,
                        TraceContext.requestId(), TraceContext.traceId()));
    }
}
