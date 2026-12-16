package com.pay.milipay.access.filter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.access.route.PathFamily;
import com.pay.milipay.common.toolkit.OpenApiAttributes;
import com.pay.milipay.common.toolkit.SignatureCanonicalizer;
import com.pay.milipay.access.service.ApiLogService;
import com.pay.milipay.access.service.QuotaService;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.error.ErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.contracts.merchant.AppCredentialApi.AppSnapshot;
import com.pay.milipay.contracts.merchant.AppCredentialApi.Signature;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.context.TenantContext;
import com.pay.milipay.isolation.context.TenantPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

/**
 * 开放 API 验签与配额过滤器（P2-06，02/12 §3/§9）。
 *
 * <p>顺序由 D3 固定：AccessLog(1) → 本过滤器(2) → AuthGuard(3) → 业务。
 * 只处理交易/查询/扩展/辅助族；身份族与后台族不走应用签名。</p>
 *
 * <p>失败语义：缺头/错签/时间偏移/nonce 重放 401；IP 白名单为空或不匹配 403；
 * 配额 429 + RateLimit/Retry-After + reset_at；凭据/限流依赖不可用 503（fail-closed）。
 * 所有已识别应用的响应（含 4xx/5xx/429）都带响应签名，唯一例外 GET /v1/helper/ping。</p>
 */
@Component
@Order(2)
@ConditionalOnProperty(prefix = "pay.access", name = "enabled", havingValue = "true")
public class OpenApiSignatureFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(OpenApiSignatureFilter.class);
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    public static final String ATTR_APP_ID = OpenApiAttributes.APP_ID;
    public static final String ATTR_TENANT_ID = OpenApiAttributes.TENANT_ID;
    public static final String ATTR_KEY_ID = OpenApiAttributes.KEY_ID;
    public static final String ATTR_NONCE = OpenApiAttributes.NONCE;

    private final ObjectMapper objectMapper;
    private final com.pay.milipay.access.config.AccessRedisFacade redisFacade;
    private final ObjectProvider<AppCredentialApi> credentialProvider;
    private final QuotaService quotaService;
    private final ApiLogService apiLogService;

    public OpenApiSignatureFilter(ObjectMapper objectMapper, com.pay.milipay.access.config.AccessRedisFacade redisFacade,
                                  ObjectProvider<AppCredentialApi> credentialProvider,
                                  QuotaService quotaService, ApiLogService apiLogService) {
        this.objectMapper = objectMapper;
        this.redisFacade = redisFacade;
        this.credentialProvider = credentialProvider;
        this.quotaService = quotaService;
        this.apiLogService = apiLogService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (!PathFamily.requiresAppSignature(path)) {
            return true;
        }
        return PathFamily.isPublic(request.getMethod(), path)
                || "OPTIONS".equalsIgnoreCase(request.getMethod());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        long start = System.nanoTime();
        // SEC-01：签名校验前先以平台域访问 app 凭据；解析出应用后切换为商户域。
        TenantContext.set(TenantPrincipal.platform("OPENAPI"));
        CachedBodyRequest cachedRequest = new CachedBodyRequest(request);
        ContentCachingResponseWrapper wrapped = new ContentCachingResponseWrapper(response);
        String appId = request.getHeader("X-App-Id");
        String nonce = request.getHeader("X-Nonce");
        String tenantId = null;
        boolean appKnown = false;

        try {
            if (isBlank(appId) || isBlank(nonce) || isBlank(request.getHeader("X-Timestamp"))
                    || isBlank(request.getHeader("X-Signature"))) {
                writeError(wrapped, 401, CommonErrorCode.SIGN_INVALID, null);
                return;
            }
            AppCredentialApi credentials = credentialProvider.getIfAvailable();
            if (credentials == null) {
                writeError(wrapped, 503, CommonErrorCode.DEPENDENCY_UNAVAILABLE, null);
                return;
            }
            Optional<AppSnapshot> appOpt = credentials.find(appId);
            if (appOpt.isEmpty() || !"ACTIVE".equalsIgnoreCase(appOpt.get().status())) {
                writeError(wrapped, 401, CommonErrorCode.APP_NOT_FOUND, null);
                return;
            }
            AppSnapshot app = appOpt.get();
            appKnown = true;
            tenantId = app.tenantId();
            TenantContext.set(new TenantPrincipal(app.tenantId(), null, DataScope.MERCHANT,
                    "OPENAPI", app.mchNo()));
            request.setAttribute(ATTR_APP_ID, app.appId());
            request.setAttribute(ATTR_TENANT_ID, app.tenantId());
            request.setAttribute(ATTR_NONCE, nonce);

            String signType = request.getHeader("X-Sign-Type");
            if (!isBlank(signType) && !"HMAC_SHA256".equalsIgnoreCase(signType)) {
                writeError(wrapped, 401, CommonErrorCode.SIGN_ALG_NOT_SUPPORTED, null);
                return;
            }
            if (!"HMAC_SHA256".equalsIgnoreCase(
                    app.signType() == null ? "HMAC_SHA256" : app.signType())) {
                writeError(wrapped, 401, CommonErrorCode.SIGN_ALG_NOT_SUPPORTED, null);
                return;
            }
            if (app.ipWhitelist().isEmpty() || !ipAllowed(request.getRemoteAddr(), app.ipWhitelist())) {
                writeError(wrapped, 403, CommonErrorCode.IP_NOT_ALLOWED, null);
                return;
            }
            String timestamp = request.getHeader("X-Timestamp");
            if (!SignatureCanonicalizer.withinWindow(timestamp, Instant.now(),
                    SignatureCanonicalizer.DEFAULT_WINDOW)) {
                writeError(wrapped, 401, CommonErrorCode.SIGN_INVALID, null);
                return;
            }
            if (!reserveNonce(appId, nonce)) {
                writeError(wrapped, 401, CommonErrorCode.SIGN_INVALID, null);
                return;
            }

            String pathWithQuery = request.getRequestURI()
                    + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
            String canonical = SignatureCanonicalizer.requestCanonical(appId, timestamp, nonce,
                    request.getMethod(), pathWithQuery, cachedRequest.body());
            if (!credentials.verify(appId, canonical, request.getHeader("X-Signature"))) {
                writeError(wrapped, 401, CommonErrorCode.SIGN_INVALID, null);
                return;
            }

            QuotaService.QuotaDecision quota;
            try {
                quota = quotaService.consume(tenantId, appId);
            } catch (Exception e) {
                log.warn("quota check failed appId={}", appId, e);
                writeError(wrapped, 503, CommonErrorCode.DEPENDENCY_UNAVAILABLE, null);
                return;
            }
            applyQuotaHeaders(wrapped, quota);
            if (!quota.allowed()) {
                writeRateLimited(wrapped, quota);
                return;
            }

            credentials.currentKeyId(appId).ifPresent(keyId -> request.setAttribute(ATTR_KEY_ID, keyId));
            filterChain.doFilter(cachedRequest, wrapped);
        } catch (com.pay.milipay.common.error.BizException e) {
            int status = e.errorCode() == CommonErrorCode.DEPENDENCY_UNAVAILABLE ? 503 : 400;
            writeError(wrapped, status, e.errorCode(), null);
        } catch (RuntimeException e) {
            log.error("open api filter error path={}", request.getRequestURI(), e);
            if (wrapped.getStatus() < 400) {
                writeError(wrapped, 500, CommonErrorCode.INTERNAL_ERROR, null);
            }
        } finally {
            signResponse(wrapped, cachedRequest, appKnown ? appId : null, tenantId, nonce);
            int costMs = (int) ((System.nanoTime() - start) / 1_000_000L);
            if (appKnown) {
                apiLogService.record(appId, tenantId, request.getRequestURI(), request.getMethod(),
                        wrapped.getStatus(), extractBizCode(wrapped), costMs, request.getRemoteAddr());
            }
            wrapped.copyBodyToResponse();
            TenantContext.clear();
        }
    }

    /**
     * nonce 防重放：Redis SETNX + TTL=时间窗。Redis 不可用时 fail-closed（503），
     * 不能因为没有 Redis 就跳过重放校验。
     */
    private boolean reserveNonce(String appId, String nonce) {
        try {
            Boolean first = redisFacade.reserveNonce("pay:nonce:" + appId + ":" + nonce, Duration.ofMinutes(5));
            return Boolean.TRUE.equals(first);
        } catch (RuntimeException e) {
            log.warn("nonce store unavailable appId={}", appId);
            // 无法判定重放时必须拒绝；用依赖故障表达，避免商户重试同一请求
            throw new com.pay.milipay.common.error.BizException(
                    CommonErrorCode.DEPENDENCY_UNAVAILABLE, "防重放依赖不可用");
        }
    }

    private void signResponse(ContentCachingResponseWrapper response, HttpServletRequest request,
                              String appId, String tenantId, String nonce) {
        if (appId == null || nonce == null || PathFamily.isPublic(request.getMethod(), request.getRequestURI())) {
            return;
        }
        AppCredentialApi credentials = credentialProvider.getIfAvailable();
        if (credentials == null) {
            return;
        }
        byte[] body = response.getContentAsByteArray();
        String timestamp = OffsetDateTime.now(ZONE).format(ISO);
        String canonical = SignatureCanonicalizer.responseCanonical(appId, timestamp, nonce,
                response.getStatus(), body);
        credentials.sign(appId, canonical).ifPresent(sig -> {
            response.setHeader("X-Response-Signature", sig.value());
            response.setHeader("X-Response-Signature-Alg", "HMAC_SHA256");
            response.setHeader("X-Response-Timestamp", timestamp);
            response.setHeader("X-Key-Id", sig.keyId());
        });
    }

    private void applyQuotaHeaders(HttpServletResponse response, QuotaService.QuotaDecision quota) {
        response.setHeader("X-RateLimit-Limit", Integer.toString(quota.limit()));
        response.setHeader("X-RateLimit-Remaining", Integer.toString(Math.max(0, quota.limit() - quota.used())));
        response.setHeader("X-RateLimit-Reset", Long.toString(quota.resetEpochSec()));
        if (!quota.allowed() && quota.retryAfterSec() > 0) {
            response.setHeader("Retry-After", Long.toString(quota.retryAfterSec()));
        }
    }

    private void writeRateLimited(HttpServletResponse response, QuotaService.QuotaDecision quota)
            throws IOException {
        Map<String, Object> body = errorBody(CommonErrorCode.RATE_LIMITED, "调用配额已用尽");
        body.put("data", Map.of(
                "quota_type", quota.quotaType(),
                "limit", quota.limit(),
                "used", quota.used(),
                "reset_at", quota.resetAtIso()));
        response.setStatus(429);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), body);
    }

    private void writeError(HttpServletResponse response, int status, ErrorCode code, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(),
                errorBody(code, message == null ? code.message() : message));
    }

    private Map<String, Object> errorBody(ErrorCode code, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code.code());
        body.put("message", message);
        body.put("request_id", TraceContext.requestId());
        body.put("retryable", code.retryable());
        body.put("action", code.action().name());
        body.put("doc_url", code.docUrl());
        body.put("trace_id", TraceContext.traceId());
        return body;
    }

    private String extractBizCode(ContentCachingResponseWrapper response) {
        if (response.getContentSize() == 0 || response.getContentSize() > 8192) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(response.getContentAsByteArray());
            JsonNode code = node.get("code");
            return code == null ? null : code.asText();
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean ipAllowed(String remoteAddr, java.util.Set<String> whitelist) {
        if (remoteAddr == null) {
            return false;
        }
        String normalized = normalizeIp(remoteAddr);
        return whitelist.stream().map(OpenApiSignatureFilter::normalizeIp)
                .anyMatch(normalized::equals);
    }

    private static String normalizeIp(String ip) {
        String value = ip == null ? "" : ip.trim();
        // IPv4-mapped IPv6 与 loopback 统一，避免本地联调因写法不同误拒
        if (value.startsWith("::ffff:")) {
            return value.substring("::ffff:".length());
        }
        return "0:0:0:0:0:0:0:1".equals(value) ? "::1" : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** 缓存请求体，供验签与业务重复读取；不修改字节。 */
    private static final class CachedBodyRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        CachedBodyRequest(HttpServletRequest request) throws IOException {
            super(request);
            this.body = request.getInputStream().readAllBytes();
        }

        byte[] body() {
            return body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return input.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    // 同步读取，不支持异步监听
                }

                @Override
                public int read() {
                    return input.read();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            Charset charset = getCharacterEncoding() == null
                    ? StandardCharsets.UTF_8 : Charset.forName(getCharacterEncoding());
            return new BufferedReader(new InputStreamReader(getInputStream(), charset));
        }
    }
}
