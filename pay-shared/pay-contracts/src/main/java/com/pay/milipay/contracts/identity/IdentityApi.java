package com.pay.milipay.contracts.identity;

import java.time.Instant;

/**
 * 身份域跨模块契约。只放 DTO/枚举/接口，实现由 pay-identity 提供。
 */
public interface IdentityApi {

    String CONTRACT_VERSION = "v2";

    /** 密码认证；失败抛 {@link IdentityAuthException}。 */
    AuthUser authenticate(String loginName, String rawPassword, Entry entry);

    void openSession(SessionCommand command);

    void revokeSession(String sessionId, String reason);

    boolean sessionActive(String sessionId);

    void refreshSession(String sessionId, String newTokenHash, Instant expireAt);

    MeView me(String userNo);

    int tokenVersion(String userNo);

    boolean tenantActive(String tenantId);

    void recordLogin(String userNo, String tenantId, String entry, String loginType,
                     boolean success, String failReason, String ip, String userAgent);
}
