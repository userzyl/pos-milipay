package com.pay.milipay.access.filter;

import com.pay.milipay.common.trace.TraceContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.regex.Pattern;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 入口第一道：建立 trace_id / request_id，回写响应头，并在出口清理。
 */
@Component("payRequestContextFilter")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestContextFilter extends OncePerRequestFilter {

    public static final String REQUEST_ID_HEADER = "X-Request-Id";
    public static final String TRACE_ID_HEADER = "X-Trace-Id";
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String requestId = safeHeader(request, REQUEST_ID_HEADER);
        String traceId = safeHeader(request, TRACE_ID_HEADER);
        TraceContext.Snapshot snapshot = TraceContext.begin(traceId, requestId);
        MDC.put("trace_id", snapshot.traceId());
        MDC.put("request_id", snapshot.requestId());
        response.setHeader(REQUEST_ID_HEADER, snapshot.requestId());
        response.setHeader(TRACE_ID_HEADER, snapshot.traceId());
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.clear();
            TraceContext.clear();
        }
    }

    private String safeHeader(HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return SAFE_ID.matcher(trimmed).matches() ? trimmed : null;
    }
}
