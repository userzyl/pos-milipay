package com.pay.milipay.boot.web;

import com.pay.milipay.boot.security.HmacTokenService;
import com.pay.milipay.boot.security.SecurityContext;
import com.pay.milipay.boot.security.TokenClaims;
import com.pay.milipay.common.api.Result;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.trace.TraceContext;
import com.pay.milipay.contracts.identity.AuthFailure;
import com.pay.milipay.contracts.identity.AuthUser;
import com.pay.milipay.contracts.identity.Entry;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.contracts.identity.IdentityAuthException;
import com.pay.milipay.contracts.identity.LoginRequest;
import com.pay.milipay.contracts.identity.LoginResponse;
import com.pay.milipay.contracts.identity.SessionCommand;
import com.pay.milipay.isolation.context.DataScope;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录/刷新/登出入口。登录成功只下发 HttpOnly Cookie，不在 body 返回令牌。
 */
@RestController
@RequestMapping("/v1/auth")
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class AuthController {

    private static final int SESSION_SECONDS = 1800;

    private final IdentityApi identityApi;
    private final HmacTokenService tokenService;

    public AuthController(IdentityApi identityApi, HmacTokenService tokenService) {
        this.identityApi = identityApi;
        this.tokenService = tokenService;
    }

    /**
     * 密码登录：认证成功后签发令牌、登记服务端会话、下发 HttpOnly Cookie。
     * 账号不存在/密码错/停用一律 401，避免账号枚举；租户停用 403。
     */
    @PostMapping("/login")
    public Result<LoginResponse> login(@RequestBody LoginRequest request,
                                       HttpServletRequest httpRequest,
                                       HttpServletResponse httpResponse) {
        if (request == null || request.account() == null || request.password() == null
                || request.entry() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        AuthUser user;
        try {
            user = identityApi.authenticate(request.account(), request.password(), request.entry());
        } catch (IdentityAuthException e) {
            if (e.failure() == AuthFailure.TENANT_SUSPENDED) {
                throw new BizException(CommonErrorCode.TENANT_SUSPENDED);
            }
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        Instant now = Instant.now();
        Instant expire = now.plusSeconds(SESSION_SECONDS);
        String sessionId = UUID.randomUUID().toString();
        int version = identityApi.tokenVersion(user.userNo());
        TokenClaims claims = new TokenClaims(
                user.userNo(), user.tenantId(), null, user.roles(), user.permissions(),
                scopeOf(user.ownerType()), request.entry().name(),
                "DIRECT".equalsIgnoreCase(user.ownerType()) ? "DIRECT" : "INDIRECT",
                now.getEpochSecond(), expire.getEpochSecond(), version, sessionId, false);
        String token = tokenService.issue(claims);
        identityApi.openSession(new SessionCommand(sessionId, user.tenantId(), user.userNo(),
                request.entry().name(), sha256(token), now, expire, version));
        writeCookie(httpResponse, request.entry(), token, SESSION_SECONDS);
        return Result.ok(new LoginResponse(user.userNo(), user.tenantId(), request.entry(),
                user.roles(), user.permissions(), claims.dataScope().name(), false),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * 刷新只续期，不扩大角色/数据域/只读状态（02/06 §3.3）；同时更新服务端会话哈希与过期时间。
     */
    @PostMapping("/refresh")
    public Result<LoginResponse> refresh(HttpServletResponse httpResponse) {
        TokenClaims current = SecurityContext.claims();
        if (current == null) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        Instant now = Instant.now();
        Instant expire = now.plusSeconds(SESSION_SECONDS);
        TokenClaims renewed = new TokenClaims(current.accountId(), current.tenantId(), current.spNo(),
                current.roles(), current.permissions(), current.dataScope(), current.entry(),
                current.mode(), now.getEpochSecond(), expire.getEpochSecond(), current.version(),
                current.sessionId(), current.readonly());
        String token = tokenService.issue(renewed);
        identityApi.refreshSession(current.sessionId(), sha256(token), expire);
        writeCookie(httpResponse, Entry.valueOf(current.entry()), token, SESSION_SECONDS);
        return Result.ok(new LoginResponse(current.accountId(), current.tenantId(),
                Entry.valueOf(current.entry()), current.roles(), current.permissions(),
                current.dataScope().name(), current.readonly()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * 登出必须服务端失效：写 user_session.revoked_at，不只清前端 Cookie。
     */
    @PostMapping("/logout")
    public Result<Void> logout(HttpServletResponse httpResponse) {
        TokenClaims current = SecurityContext.claims();
        if (current != null && current.sessionId() != null) {
            identityApi.revokeSession(current.sessionId(), "LOGOUT");
            clearCookie(httpResponse, Entry.valueOf(current.entry()));
        }
        return Result.ok(TraceContext.requestId(), TraceContext.traceId());
    }

    static DataScope scopeOf(String ownerType) {
        return switch (ownerType == null ? "" : ownerType) {
            case "PLATFORM" -> DataScope.PLATFORM;
            case "SP" -> DataScope.SERVICE_PROVIDER;
            case "DIRECT" -> DataScope.DIRECT_MERCHANT;
            default -> DataScope.MERCHANT;
        };
    }

    static String cookieName(Entry entry) {
        return "POS_" + entry.name() + "_SID";
    }

    private void writeCookie(HttpServletResponse response, Entry entry, String token, int maxAge) {
        response.addHeader("Set-Cookie", cookieName(entry) + "=" + token + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + maxAge);
    }

    private void clearCookie(HttpServletResponse response, Entry entry) {
        response.addHeader("Set-Cookie", cookieName(entry) + "=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0");
    }

    static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("sha256 failure", e);
        }
    }
}
