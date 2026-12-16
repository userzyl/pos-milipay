package com.pay.milipay.identity.controller.merchant;

import com.pay.milipay.identity.service.TokenService;
import com.pay.milipay.common.api.ApiError;
import com.pay.milipay.isolation.security.SecurityContext;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.isolation.security.TokenHash;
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
import com.pay.milipay.identity.service.SmsAuthService;
import com.pay.milipay.isolation.context.DataScope;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Instant;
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
    private final TokenService tokenService;
    private final SmsAuthService smsAuthService;

    /** §3.11.5 找回密码：未装配（单测）时相关端点返回 503，不伪造成功。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.identity.service.PasswordResetService> passwordResetProvider;

    public AuthController(IdentityApi identityApi, TokenService tokenService,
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
                    request.password(), request.entry(), clientIp(httpRequest), request.mfaCode());
        } catch (IdentityAuthException e) {
            // 登录失败用 401；租户停用用 403。业务码仍走 70 域，避免暴露账号/租户是否存在。
            if (e.failure() == AuthFailure.TENANT_SUSPENDED) {
                return ResponseEntity.status(403).body(ApiError.of(
                        CommonErrorCode.TENANT_SUSPENDED, CommonErrorCode.TENANT_SUSPENDED.message(),
                        TraceContext.requestId(), TraceContext.traceId()));
            }
            if (e.failure() == AuthFailure.LOCKED) {
                // F12：锁定中返回剩余秒数（响应头 + 文案 + data），不暴露账号是否存在。
                // manual 锁 retry=0：文案为"请联系管理员解锁"，data 不带秒数（与文案一致）。
                long retry = e.retryAfterSeconds();
                String message = retry > 0
                        ? "登录已锁定，请 " + retry + " 秒后重试"
                        : "登录已锁定，请联系管理员解锁";
                java.util.Map<String, Object> data = retry > 0
                        ? java.util.Map.of("retry_after_seconds", retry) : null;
                return ResponseEntity.status(401)
                        .header("Retry-After", String.valueOf(Math.max(retry, 0L)))
                        .body(ApiError.of(CommonErrorCode.AUTH_LOCKED, message,
                                TraceContext.requestId(), TraceContext.traceId(), data));
            }
            if (e.failure() == AuthFailure.MFA_REQUIRED) {
                return ResponseEntity.status(401).body(ApiError.of(
                        CommonErrorCode.MFA_REQUIRED, CommonErrorCode.MFA_REQUIRED.message(),
                        TraceContext.requestId(), TraceContext.traceId()));
            }
            if (e.failure() == AuthFailure.MFA_CODE_INVALID) {
                return ResponseEntity.status(401).body(ApiError.of(
                        CommonErrorCode.MFA_CODE_INVALID, CommonErrorCode.MFA_CODE_INVALID.message(),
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
                                      HttpServletRequest httpRequest,
                                      HttpServletResponse httpResponse) {
        if (request == null || request.tenantCode() == null || request.mobile() == null
                || request.code() == null || request.entry() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        try {
            AuthUser user = smsAuthService.login(request.tenantCode(), request.mobile(),
                    request.code(), request.entry(), clientIp(httpRequest));
            LoginResponse body = issueSession(user, request.tenantCode(), request.entry(), httpResponse);
            return ResponseEntity.ok(Result.ok(body, TraceContext.requestId(), TraceContext.traceId()));
        } catch (IdentityAuthException e) {
            if (e.failure() == AuthFailure.LOCKED) {
                // F12：与密码登录同口径——Retry-After 响应头 + data.retry_after_seconds。
                long retry = e.retryAfterSeconds();
                String message = retry > 0
                        ? "登录已锁定，请 " + retry + " 秒后重试"
                        : "登录已锁定，请联系管理员解锁";
                java.util.Map<String, Object> data = retry > 0
                        ? java.util.Map.of("retry_after_seconds", retry) : null;
                return ResponseEntity.status(401)
                        .header("Retry-After", String.valueOf(Math.max(retry, 0L)))
                        .body(ApiError.of(CommonErrorCode.AUTH_LOCKED, message,
                                TraceContext.requestId(), TraceContext.traceId(), data));
            }
            return ResponseEntity.status(401).body(ApiError.of(
                    CommonErrorCode.AUTH_INVALID, CommonErrorCode.AUTH_INVALID.message(),
                    TraceContext.requestId(), TraceContext.traceId()));
        }
    }

    /**
     * 找回密码第一步：下发短信验证码（§3.11.5）。
     * 不返回账号是否存在；验证码明文只在 local/staging 调试开关下返回。
     */
    @PostMapping("/forgot")
    public ResponseEntity<?> forgot(@RequestBody ForgotRequest request,
                                    HttpServletRequest httpRequest) {
        if (request == null || request.tenant_code() == null || request.account() == null
                || request.mobile() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        com.pay.milipay.identity.service.PasswordResetService service = passwordReset();
        com.pay.milipay.identity.service.PasswordResetService.SendResult result =
                service.sendCode(request.tenant_code(), request.account(), request.mobile(),
                        clientIp(httpRequest));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("masked_mobile", result.maskedMobile());
        result.devCode().ifPresent(code -> data.put("dev_code", code));
        return ResponseEntity.ok(Result.ok(data, TraceContext.requestId(), TraceContext.traceId()));
    }

    /** 找回密码第二步：校验短信验证码；平台岗必须携带第二管理员审批人。 */
    @PostMapping("/forgot/confirm")
    public ResponseEntity<?> forgotConfirm(@RequestBody ForgotConfirmRequest request,
                                           HttpServletRequest httpRequest) {
        if (request == null || request.tenant_code() == null || request.account() == null
                || request.code() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        com.pay.milipay.identity.service.PasswordResetService.ConfirmResult result =
                passwordReset().confirm(request.tenant_code(), request.account(),
                        request.approver(), request.code(), clientIp(httpRequest));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("request_no", result.requestNo());
        data.put("token", result.token());
        data.put("expire_at", result.expireAt());
        return ResponseEntity.ok(Result.ok(data, TraceContext.requestId(), TraceContext.traceId()));
    }

    /** 找回密码第三步：凭 15 分钟一次性令牌重置，成功后全部会话失效。 */
    @PostMapping("/forgot/reset")
    public ResponseEntity<?> forgotReset(@RequestBody ForgotResetRequest request) {
        if (request == null || request.token() == null || request.new_password() == null) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        passwordReset().reset(request.token(), request.new_password());
        return ResponseEntity.ok(Result.ok(TraceContext.requestId(), TraceContext.traceId()));
    }

    /** §3.11.5：当前账号设备列表（活跃会话）。 */
    @org.springframework.web.bind.annotation.GetMapping("/devices")
    public Result<java.util.List<java.util.Map<String, Object>>> devices() {
        TokenClaims claims = SecurityContext.claims();
        if (claims == null) {
            throw new BizException(CommonErrorCode.AUTH_INVALID);
        }
        return Result.ok(identityApi.activeSessions(claims.accountId()),
                TraceContext.requestId(), TraceContext.traceId());
    }

    private com.pay.milipay.identity.service.PasswordResetService passwordReset() {
        com.pay.milipay.identity.service.PasswordResetService service =
                passwordResetProvider == null ? null : passwordResetProvider.getIfAvailable();
        if (service == null) {
            throw new BizException(CommonErrorCode.DEPENDENCY_UNAVAILABLE, "找回密码服务未装配");
        }
        return service;
    }

    public record ForgotRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_code") String tenant_code,
            @com.fasterxml.jackson.annotation.JsonProperty("account") String account,
            @com.fasterxml.jackson.annotation.JsonProperty("mobile") String mobile) {
    }

    public record ForgotConfirmRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("tenant_code") String tenant_code,
            @com.fasterxml.jackson.annotation.JsonProperty("account") String account,
            @com.fasterxml.jackson.annotation.JsonProperty("approver") String approver,
            @com.fasterxml.jackson.annotation.JsonProperty("code") String code) {
    }

    public record ForgotResetRequest(
            @com.fasterxml.jackson.annotation.JsonProperty("token") String token,
            @com.fasterxml.jackson.annotation.JsonProperty("new_password") String new_password) {
    }

    private LoginResponse issueSession(AuthUser user, String tenantCode, Entry entry,
                                       HttpServletResponse httpResponse) {
        Instant now = Instant.now();
        Instant expire = now.plusSeconds(SESSION_SECONDS);
        String sessionId = UUID.randomUUID().toString();
        int version = identityApi.tokenVersion(user.userNo());
        TokenClaims claims = new TokenClaims(
                user.userNo(), user.tenantId(), user.spNo(), user.roles(), java.util.List.of(),
                scopeOf(user.ownerType()), entry.name(),
                "DIRECT".equalsIgnoreCase(user.ownerType()) ? "DIRECT" : "INDIRECT",
                now.getEpochSecond(), expire.getEpochSecond(), version, sessionId, false,
                user.pwdMustChange());
        String token = tokenService.issue(claims);
        // §3.11.5：单账号默认单会话——新登录签发前撤销该账号其它未失效会话
        identityApi.revokeOtherSessions(user.userNo(), sessionId, "SINGLE_SESSION");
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
        // 同一秒内重复刷新时 issuedAt/expiresAt 会与当前令牌完全相同，签出的令牌字节一致，
        // 哈希不轮换等于旧令牌仍可用。expiresAt 至少比上一枚多 1 秒，保证轮换必然生效。
        long expireEpoch = now.getEpochSecond() + SESSION_SECONDS;
        if (expireEpoch <= current.expiresAt()) {
            expireEpoch = current.expiresAt() + 1;
        }
        Instant expire = Instant.ofEpochSecond(expireEpoch);
        TokenClaims renewed = new TokenClaims(current.accountId(), current.tenantId(), current.spNo(),
                current.roles(), java.util.List.of(), current.dataScope(), current.entry(),
                current.mode(), now.getEpochSecond(), expireEpoch, current.version(),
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
        return entry.cookieName();
    }

    private void writeCookie(HttpServletResponse response, Entry entry, String token, int maxAge) {
        response.addHeader("Set-Cookie", cookieName(entry) + "=" + token + "; Path=/; HttpOnly; SameSite=Lax; Max-Age=" + maxAge);
    }

    private void clearCookie(HttpServletResponse response, Entry entry) {
        response.addHeader("Set-Cookie", cookieName(entry) + "=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0");
    }

    /** F12：取可信首跳客户端 IP；容器已配置可信代理。 */
    private static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        return request.getRemoteAddr();
    }

    static String sha256(String value) {        return TokenHash.sha256(value);
    }
}
