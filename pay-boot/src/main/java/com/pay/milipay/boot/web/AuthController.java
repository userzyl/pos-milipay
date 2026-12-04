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
import com.pay.milipay.contracts.identity.ChangePasswordRequest;
import com.pay.milipay.contracts.identity.IdentityAuthException;
import com.pay.milipay.contracts.identity.LoginRequest;
import com.pay.milipay.contracts.identity.LoginResponse;
import com.pay.milipay.contracts.identity.SessionCommand;
import com.pay.milipay.contracts.identity.SmsLoginRequest;
import com.pay.milipay.contracts.identity.SmsSendRequest;
import com.pay.milipay.contracts.identity.SmsThrottledException;
import com.pay.milipay.identity.SmsAuthService;
import com.pay.milipay.isolation.context.DataScope;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.ResponseEntity;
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

    private static final org.slf4j.Logger AUDIT = org.slf4j.LoggerFactory.getLogger("AUDIT");
    private static final int SESSION_SECONDS = 1800;

    private final IdentityApi identityApi;
    private final HmacTokenService tokenService;
    private final SmsAuthService smsAuthService;

    public AuthController(IdentityApi identityApi, HmacTokenService tokenService,
                          SmsAuthService smsAuthService) {
        this.identityApi = identityApi;
        this.tokenService = tokenService;
        this.smsAuthService = smsAuthService;
    }

    /**
     * 密码登录：认证成功后签发令牌、登记服务端会话、下发 HttpOnly Cookie。
     * 账号不存在/密码错/停用一律 401，避免账号枚举；租户停用 403。
     */
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request,
                                   HttpServletRequest httpRequest,
                                   HttpServletResponse httpResponse) {
        if (request == null || request.tenantCode() == null || request.tenantCode().isBlank()
                || request.account() == null || request.password() == null
                || request.entry() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        AuthUser user;
        try {
            user = identityApi.authenticate(request.tenantCode(), request.account(),
                    request.password(), request.entry());
        } catch (IdentityAuthException e) {
            // 登录失败用 401；租户停用用 403。业务码仍走 70 域，避免暴露账号/租户是否存在。
            if (e.failure() == AuthFailure.TENANT_SUSPENDED) {
                return ResponseEntity.status(403).body(ApiError.of(
                        CommonErrorCode.TENANT_SUSPENDED, CommonErrorCode.TENANT_SUSPENDED.message(),
                        TraceContext.requestId(), TraceContext.traceId()));
            }
            return ResponseEntity.status(401).body(ApiError.of(
                    CommonErrorCode.AUTH_INVALID, CommonErrorCode.AUTH_INVALID.message(),
                    TraceContext.requestId(), TraceContext.traceId()));
        }
        LoginResponse body = issueSession(user, request.tenantCode(), request.entry(), httpResponse);
        return ResponseEntity.ok(Result.ok(body, TraceContext.requestId(), TraceContext.traceId()));
    }

    /**
     * 短信发送：仅 PARTNER/MCH；60s/日 10 条频控；明文验证码不入日志。
     * 仅当 pay.identity.expose-sms-code=true（local/staging 调试）时返回 dev_code。
     */
    @PostMapping("/sms/send")
    public ResponseEntity<?> sendSms(@RequestBody SmsSendRequest request) {
        if (request == null || request.tenantCode() == null || request.mobile() == null
                || request.entry() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        try {
            SmsAuthService.SendResult result = smsAuthService.send(
                    request.tenantCode(), request.mobile(), request.entry(), null);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("masked_mobile", result.maskedMobile());
            result.devCode().ifPresent(code -> data.put("dev_code", code));
            return ResponseEntity.ok(Result.ok(data, TraceContext.requestId(), TraceContext.traceId()));
        } catch (SmsThrottledException e) {
            return ResponseEntity.status(429).body(ApiError.of(
                    CommonErrorCode.RATE_LIMITED, "稍后再试", TraceContext.requestId(), TraceContext.traceId()));
        } catch (IdentityAuthException e) {
            return ResponseEntity.status(401).body(ApiError.of(
                    CommonErrorCode.AUTH_INVALID, CommonErrorCode.AUTH_INVALID.message(),
                    TraceContext.requestId(), TraceContext.traceId()));
        }
    }

    /**
     * 短信登录：验证码单次使用、5 分钟有效、错 5 次作废；成功后与密码登录共用会话签发。
     */
    @PostMapping("/sms/login")
    public ResponseEntity<?> smsLogin(@RequestBody SmsLoginRequest request,
                                      HttpServletResponse httpResponse) {
        if (request == null || request.tenantCode() == null || request.mobile() == null
                || request.code() == null || request.entry() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        try {
            AuthUser user = smsAuthService.login(request.tenantCode(), request.mobile(),
                    request.code(), request.entry());
            LoginResponse body = issueSession(user, request.tenantCode(), request.entry(), httpResponse);
            return ResponseEntity.ok(Result.ok(body, TraceContext.requestId(), TraceContext.traceId()));
        } catch (IdentityAuthException e) {
            return ResponseEntity.status(401).body(ApiError.of(
                    CommonErrorCode.AUTH_INVALID, CommonErrorCode.AUTH_INVALID.message(),
                    TraceContext.requestId(), TraceContext.traceId()));
        }
    }

    private LoginResponse issueSession(AuthUser user, String tenantCode, Entry entry,
                                       HttpServletResponse httpResponse) {
        Instant now = Instant.now();
        Instant expire = now.plusSeconds(SESSION_SECONDS);
        String sessionId = UUID.randomUUID().toString();
        int version = identityApi.tokenVersion(user.userNo());
        TokenClaims claims = new TokenClaims(
                user.userNo(), user.tenantId(), null, user.roles(), user.permissions(),
                scopeOf(user.ownerType()), entry.name(),
                "DIRECT".equalsIgnoreCase(user.ownerType()) ? "DIRECT" : "INDIRECT",
                now.getEpochSecond(), expire.getEpochSecond(), version, sessionId, false,
                user.pwdMustChange());
        String token = tokenService.issue(claims);
        identityApi.openSession(new SessionCommand(sessionId, user.tenantId(), user.userNo(),
                entry.name(), sha256(token), now, expire, version));
        writeCookie(httpResponse, entry, token, SESSION_SECONDS);
        return new LoginResponse(user.userNo(), user.tenantId(), tenantCode, entry,
                user.roles(), user.permissions(), claims.dataScope().name(), false,
                user.pwdMustChange());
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
                current.sessionId(), current.readonly(), current.pwdMustChange());
        String token = tokenService.issue(renewed);
        identityApi.refreshSession(current.sessionId(), sha256(token), expire);
        writeCookie(httpResponse, Entry.valueOf(current.entry()), token, SESSION_SECONDS);
        return Result.ok(new LoginResponse(current.accountId(), current.tenantId(),
                null, Entry.valueOf(current.entry()), current.roles(), current.permissions(),
                current.dataScope().name(), current.readonly(), current.pwdMustChange()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    /**
     * 改密：旧密码校验通过才写新 bcrypt 哈希；token_version +1 并撤销全部会话，
     * 旧令牌下一次请求即失效。成功后清 Cookie，要求重新登录。
     */
    @PostMapping("/password")
    public ResponseEntity<?> changePassword(@RequestBody ChangePasswordRequest request,
                                            HttpServletResponse httpResponse) {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        if (request == null || request.oldPassword() == null || request.newPassword() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        try {
            identityApi.changePassword(claims.accountId(), request.oldPassword(), request.newPassword());
        } catch (IdentityAuthException e) {
            return ResponseEntity.status(401).body(ApiError.of(
                    CommonErrorCode.AUTH_INVALID, CommonErrorCode.AUTH_INVALID.message(),
                    TraceContext.requestId(), TraceContext.traceId()));
        }
        AUDIT.info("action=PASSWORD_CHANGED actor={} tenant={}", claims.accountId(), claims.tenantId());
        clearCookie(httpResponse, Entry.valueOf(claims.entry()));
        return ResponseEntity.ok(Result.ok(TraceContext.requestId(), TraceContext.traceId()));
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
