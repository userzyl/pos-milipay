package com.pay.milipay.identity;

import com.pay.milipay.contracts.identity.SessionCommand;
import java.util.List;
import java.util.Optional;

/**
 * 身份持久化端口。实现可在 MyBatis/测试内存间替换，服务层不依赖 SQL。
 */
public interface IdentityRepository {

    record UserRecord(String userNo, String tenantId, String ownerType, String loginName,
                      String passwordHash, String status, int tokenVersion, boolean pwdMustChange) {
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

    boolean sessionActive(String sessionId);

    void revokeSession(String sessionId, String reason);

    void refreshSession(String sessionId, String tokenHash, java.time.Instant expireAt);

    void recordLogin(String userNo, String tenantId, String entry, String loginType,
                     boolean success, String failReason, String ip, String userAgent);
}
