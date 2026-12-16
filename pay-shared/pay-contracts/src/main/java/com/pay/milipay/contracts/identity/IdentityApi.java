package com.pay.milipay.contracts.identity;

import java.time.Instant;

/**
 * 身份域跨模块契约。只放 DTO/枚举/接口，实现由 pay-identity 提供。
 */
public interface IdentityApi {

    String CONTRACT_VERSION = "v3";

    /** 密码认证；tenantCode 解析租户，失败抛 {@link IdentityAuthException}。 */
    AuthUser authenticate(String tenantCode, String loginName, String rawPassword, Entry entry);

    /**
     * 带客户端 IP 与动态口令的登录认证（F12）。
     * 默认实现忽略两个新参数；pay-identity 覆盖，用于登录锁定与 MFA。
     */
    default AuthUser authenticate(String tenantCode, String loginName, String rawPassword,
                                  Entry entry, String clientIp, String mfaCode) {
        return authenticate(tenantCode, loginName, rawPassword, entry);
    }

    void openSession(SessionCommand command);

    void revokeSession(String sessionId, String reason);

    /**
     * 会话仍有效：未吊销、未过期，且令牌哈希与会话登记的刷新令牌哈希一致（F15 G1 轮换即失效）。
     * 只比对 sessionId 会让刷新前的旧令牌继续可用，必须同时比哈希与令牌版本。
     */
    boolean sessionActive(String sessionId, String tokenHash, int tokenVersion);

    void refreshSession(String sessionId, String newTokenHash, Instant expireAt);

    MeView me(String userNo);

    int tokenVersion(String userNo);

    boolean tenantActive(String tenantId);

    void recordLogin(String userNo, String tenantId, String entry, String loginType,
                     boolean success, String failReason, String ip, String userAgent);

    /** 改密：校验旧密码，写新哈希，token_version +1，并撤销该账号全部会话。 */
    void changePassword(String userNo, String oldPassword, String newPassword);

    /** 二次验证：敏感操作（view-as 进出等）用当前密码复核。 */
    boolean verifyPassword(String userNo, String rawPassword);

    /** 服务端角色查询：划付复核人等敏感操作不得信任请求体自报角色。 */
    java.util.List<String> rolesOf(String tenantId, String userNo);

    /** 服务端权限查询：令牌不携带全量权限码，由会话层按用户实时取权限。 */
    java.util.List<String> permissionsOf(String tenantId, String userNo);

    /**
     * F08：停用某主体名下全部账号（服务商停用/清退时级联）。默认不实现返回 0。
     *
     * @return 实际停用的账号数
     */
    default int disableOwnerAccounts(String tenantId, String ownerType, String ownerNo,
                                     String reason, String operator) {
        return 0;
    }

    /** §3.11.5：单账号默认单会话，登录时撤销该账号其它会话（默认不实现，兼容旧装配）。 */
    default void revokeOtherSessions(String userNo, String keepSessionId, String reason) {
    }

    /** §3.11.5：设备列表（活跃会话）。 */
    default java.util.List<java.util.Map<String, Object>> activeSessions(String userNo) {
        return java.util.List.of();
    }
}
