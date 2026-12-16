package com.pay.milipay.identity.repository.impl;

import com.pay.milipay.contracts.identity.SessionCommand;
import com.pay.milipay.identity.repository.IdentityRepository;
import com.pay.milipay.identity.mapper.IdentityMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

/**
 * 身份持久化适配器：把 MyBatis 行映射为服务层记录。
 * 会话只存令牌 SHA-256 哈希，登出写 revoked_at；禁止在 SQL 外拼字符串。
 */
@Repository
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class MyBatisIdentityRepository implements IdentityRepository {

    private final IdentityMapper mapper;

    public MyBatisIdentityRepository(IdentityMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<String> findTenantIdByCode(String tenantCode) {
        return Optional.ofNullable(mapper.findTenantIdByCode(tenantCode));
    }

    @Override
    public List<UserRecord> findUsers(String tenantId, String loginName) {
        return mapper.findUsers(tenantId, loginName).stream()
                .map(row -> new UserRecord(
                        str(row, "userNo"), str(row, "tenantId"), str(row, "ownerType"),
                        str(row, "ownerNo"), str(row, "loginName"), str(row, "passwordHash"), str(row, "status"),
                        integer(row, "tokenVersion"), bool(row, "pwdMustChange"),
                        bool(row, "mfaEnabled"), str(row, "mfaSecret"),
                        localDateTime(row, "passwordChangedAt")))
                .toList();
    }

    @Override
    public Optional<LeaseRecord> findLease(String tenantId) {
        Map<String, Object> row = mapper.findLease(tenantId);
        if (row == null) {
            return Optional.empty();
        }
        return Optional.of(new LeaseRecord(str(row, "status"), str(row, "suspendLevel")));
    }

    @Override
    public List<String> findRoles(String tenantId, String userNo) {
        return mapper.findRoles(tenantId, userNo);
    }

    @Override
    public List<String> findPermissions(String tenantId, String userNo) {
        return mapper.findPermissions(tenantId, userNo);
    }

    @Override
    public Optional<MeRecord> findMe(String userNo) {
        Map<String, Object> row = mapper.findMe(userNo);
        if (row == null) {
            return Optional.empty();
        }
        return Optional.of(new MeRecord(str(row, "userNo"), str(row, "loginName"),
                str(row, "tenantId"), str(row, "ownerType")));
    }

    @Override
    public Optional<Integer> findTokenVersion(String userNo) {
        return Optional.ofNullable(mapper.findTokenVersion(userNo));
    }

    @Override
    public Optional<UserRecord> findUserByMobileHash(String tenantId, String mobileHash) {
        List<Map<String, Object>> rows = mapper.findUsersByMobileHash(tenantId, mobileHash).stream()
                .filter(row -> tenantId == null || tenantId.equals(str(row, "tenantId")))
                .toList();
        if (rows.size() != 1) {
            return Optional.empty();
        }
        Map<String, Object> row = rows.get(0);
        return Optional.of(new UserRecord(str(row, "userNo"), str(row, "tenantId"),
                str(row, "ownerType"), str(row, "ownerNo"), str(row, "loginName"), str(row, "passwordHash"),
                str(row, "status"), integer(row, "tokenVersion"), bool(row, "pwdMustChange"),
                bool(row, "mfaEnabled"), str(row, "mfaSecret"),
                localDateTime(row, "passwordChangedAt")));
    }

    @Override
    public void revokeOtherSessions(String userNo, String keepSessionId, String reason) {
        if (userNo != null && !userNo.isBlank()) {
            mapper.revokeOtherSessions(userNo, keepSessionId, reason);
        }
    }

    @Override
    public java.util.List<java.util.Map<String, Object>> activeSessions(String userNo) {
        return userNo == null || userNo.isBlank() ? java.util.List.of()
                : mapper.listActiveSessions(userNo);
    }

    @Override
    public java.util.List<String> findUserNosByOwner(String tenantId, String ownerType, String ownerNo) {
        if (tenantId == null || tenantId.isBlank() || ownerType == null || ownerNo == null) {
            return java.util.List.of();
        }
        return mapper.findUserNosByOwner(tenantId, ownerType, ownerNo);
    }

    @Override
    public Optional<SmsRecord> findLatestSms(String tenantId, String mobileHash, String scene) {
        Map<String, Object> row = mapper.findLatestSmsRow(tenantId, mobileHash, scene);
        if (row == null) {
            return Optional.empty();
        }
        return Optional.of(new SmsRecord(
                ((Number) row.get("id")).longValue(), str(row, "codeHash"),
                integer(row, "failCount"), instant(row.get("expireAt")),
                instant(row.get("usedAt")), instant(row.get("createdAt"))));
    }

    @Override
    public int countSmsToday(String tenantId, String mobileHash, String scene) {
        return mapper.countSmsToday(tenantId, mobileHash, scene);
    }

    @Override
    public void insertSms(String tenantId, String mobileHash, String mobileMask, String scene,
                          String codeHash, int sendCount, java.time.Instant expireAt, String requestIp) {
        mapper.insertSms(tenantId, mobileHash, mobileMask, scene, codeHash, sendCount,
                Timestamp.from(expireAt), requestIp);
    }

    @Override
    public void incrementSmsFail(long id) {
        mapper.incrementSmsFail(id);
    }

    @Override
    public void markSmsUsed(long id) {
        mapper.markSmsUsed(id);
    }

    @Override
    public Optional<String> findPasswordHash(String userNo) {
        return Optional.ofNullable(mapper.findPasswordHash(userNo));
    }

    @Override
    public void changePassword(String userNo, String passwordHash) {
        mapper.changePassword(userNo, passwordHash);
    }

    @Override
    public void revokeUserSessions(String userNo) {
        mapper.revokeUserSessions(userNo);
    }

    @Override
    public void openSession(SessionCommand command) {
        mapper.insertSession(command.sessionId(), command.tenantId(), command.userNo(),
                command.entry(), command.tokenHash(),
                Timestamp.from(command.issuedAt()), Timestamp.from(command.expireAt()),
                command.tokenVersion());
    }

    @Override
    public boolean sessionActive(String sessionId, String tokenHash, int tokenVersion) {
        return mapper.countActiveSession(sessionId, tokenHash, tokenVersion) > 0;
    }

    @Override
    public void revokeSession(String sessionId, String reason) {
        mapper.revokeSession(sessionId, reason);
    }

    @Override
    public void refreshSession(String sessionId, String tokenHash, Instant expireAt) {
        mapper.refreshSession(sessionId, tokenHash, Timestamp.from(expireAt));
    }

    @Override
    public void recordLogin(String userNo, String tenantId, String entry, String loginType,
                            boolean success, String failReason, String ip, String userAgent) {
        mapper.insertLoginLog(userNo, tenantId, entry, loginType,
                success ? "SUCCESS" : "FAIL", failReason, ip, userAgent);
    }

    private String str(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value == null ? null : value.toString();
    }

    private boolean bool(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value instanceof Number number ? number.intValue() != 0 : Boolean.TRUE.equals(value);
    }

    private int integer(Map<String, Object> row, String key) {
        Object value = row.get(key);
        return value instanceof Number number ? number.intValue() : 0;
    }

    private java.time.LocalDateTime localDateTime(Map<String, Object> row, String key) {
        Object value = row.get(key);
        if (value instanceof java.time.LocalDateTime ldt) return ldt;
        if (value instanceof java.sql.Timestamp ts) return ts.toLocalDateTime();
        return null;
    }

    private java.time.Instant instant(Object value) {
        if (value == null) return null;
        if (value instanceof java.sql.Timestamp ts) return ts.toInstant();
        if (value instanceof java.time.LocalDateTime ldt) return ldt.atZone(java.time.ZoneId.systemDefault()).toInstant();
        return null;
    }
}
