package com.pay.milipay.identity.repository;

import com.pay.milipay.contracts.identity.SessionCommand;
import java.util.List;
import java.util.Optional;

/**
 * 身份持久化端口。实现可在 MyBatis/测试内存间替换，服务层不依赖 SQL。
 */
public interface IdentityRepository {

    record UserRecord(String userNo, String tenantId, String ownerType, String ownerNo,
                      String loginName, String passwordHash, String status, int tokenVersion,
                      boolean pwdMustChange, boolean mfaEnabled, String mfaSecret,
                      java.time.LocalDateTime passwordChangedAt) {

        /** 兼容旧构造：未含 MFA 字段。 */
        public UserRecord(String userNo, String tenantId, String ownerType, String ownerNo,
                          String loginName, String passwordHash, String status, int tokenVersion,
                          boolean pwdMustChange) {
            this(userNo, tenantId, ownerType, ownerNo, loginName, passwordHash, status,
                    tokenVersion, pwdMustChange, false, null, null);
        }

        /** 兼容 F12 构造：未含最近改密时间。 */
        public UserRecord(String userNo, String tenantId, String ownerType, String ownerNo,
                          String loginName, String passwordHash, String status, int tokenVersion,
                          boolean pwdMustChange, boolean mfaEnabled, String mfaSecret) {
            this(userNo, tenantId, ownerType, ownerNo, loginName, passwordHash, status,
                    tokenVersion, pwdMustChange, mfaEnabled, mfaSecret, null);
        }
    }

    record LeaseRecord(String status, String suspendLevel) {
    }

    record MeRecord(String userNo, String loginName, String tenantId, String ownerType) {
    }

    Optional<String> findTenantIdByCode(String tenantCode);

    List<UserRecord> findUsers(String tenantId, String loginName);

    Optional<LeaseRecord> findLease(String tenantId);

    List<String> findRoles(String tenantId, String userNo);

    List<String> findPermissions(String tenantId, String userNo);

    Optional<MeRecord> findMe(String userNo);

    Optional<Integer> findTokenVersion(String userNo);

    Optional<UserRecord> findUserByMobileHash(String tenantId, String mobileHash);

    record SmsRecord(long id, String codeHash, int failCount,
                     java.time.Instant expireAt, java.time.Instant usedAt,
                     java.time.Instant createdAt) {
    }

    Optional<SmsRecord> findLatestSms(String tenantId, String mobileHash, String scene);

    int countSmsToday(String tenantId, String mobileHash, String scene);

    void insertSms(String tenantId, String mobileHash, String mobileMask, String scene,
                   String codeHash, int sendCount, java.time.Instant expireAt, String requestIp);

    void incrementSmsFail(long id);

    void markSmsUsed(long id);

    Optional<String> findPasswordHash(String userNo);

    void changePassword(String userNo, String passwordHash);

    void revokeUserSessions(String userNo);

    void openSession(SessionCommand command);

    boolean sessionActive(String sessionId, String tokenHash, int tokenVersion);

    void revokeSession(String sessionId, String reason);

    void refreshSession(String sessionId, String tokenHash, java.time.Instant expireAt);

    void recordLogin(String userNo, String tenantId, String entry, String loginType,
                     boolean success, String failReason, String ip, String userAgent);

    /** F08：按主体查账号（服务商停用级联）；未实现返回空。 */
    default List<String> findUserNosByOwner(String tenantId, String ownerType, String ownerNo) {
        return List.of();
    }

    /** §3.11.5：单账号默认单会话，登录时撤销该账号其它会话。 */
    default void revokeOtherSessions(String userNo, String keepSessionId, String reason) {
    }

    /** §3.11.5：设备列表（活跃会话）。 */
    default List<java.util.Map<String, Object>> activeSessions(String userNo) {
        return List.of();
    }
}
