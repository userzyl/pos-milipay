package com.pay.milipay.access.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 访问日志：只记路径、方法、状态、耗时，不记请求体与查询串。
 * 顺序固定为链路最外层（P2-06 D3）：AccessLog → 开放验签 → AuthGuard → 业务。
 */
@Component
@Order(1)
public class AccessLogFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger("ACCESS");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long start = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
            MDC.put("elapsed_ms", Long.toString(elapsedMs));
            log.info("method={} path={} status={}", request.getMethod(),
                    request.getRequestURI(), response.getStatus());
        }
    }
}
