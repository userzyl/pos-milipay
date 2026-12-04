package com.pay.milipay.identity;

import com.pay.milipay.contracts.identity.AuthFailure;
import com.pay.milipay.contracts.identity.AuthUser;
import com.pay.milipay.contracts.identity.Entry;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.contracts.identity.IdentityAuthException;
import com.pay.milipay.contracts.identity.MeView;
import com.pay.milipay.contracts.identity.SessionCommand;
import java.time.Instant;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 身份认证与会话服务。认证失败不区分"账号不存在/密码错"，避免账号枚举。
 */
@Service
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class IdentityAuthService implements IdentityApi {

    private final IdentityRepository repository;
    private final PasswordEncoder passwordEncoder;

    public IdentityAuthService(IdentityRepository repository, PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 密码认证。先用 tenant_code 解析租户，再在租户内查账号；无效 tenant_code 与账号不存在/
     * 密码错统一返回 BAD_CREDENTIALS，避免租户与账号枚举。同名账号可存在于不同租户，靠 tenant_code 区分。
     */
    @Override
    public AuthUser authenticate(String tenantCode, String loginName, String rawPassword, Entry entry) {
        String tenantId = repository.findTenantIdByCode(tenantCode).orElse(null);
        if (tenantId == null) {
            recordLogin(null, null, entry, false, "NO_TENANT");
            throw new IdentityAuthException(AuthFailure.BAD_CREDENTIALS);
        }
        List<IdentityRepository.UserRecord> users = repository.findUsers(tenantId, loginName);
        if (users.size() != 1) {
            recordLogin(null, null, entry, false, "NO_USER");
            throw new IdentityAuthException(AuthFailure.BAD_CREDENTIALS);
        }
        IdentityRepository.UserRecord user = users.get(0);
        if (!"ACTIVE".equals(user.status())) {
            recordLogin(user.userNo(), user.tenantId(), entry, false, "LOCKED");
            throw new IdentityAuthException(AuthFailure.DISABLED);
        }
        IdentityRepository.LeaseRecord lease = repository.findLease(user.tenantId()).orElse(null);
        if (lease == null || !"ACTIVE".equals(lease.status())) {
            recordLogin(user.userNo(), user.tenantId(), entry, false, "NO_TENANT");
            throw new IdentityAuthException(AuthFailure.TENANT_SUSPENDED);
        }
        if (rawPassword == null || !passwordEncoder.matches(rawPassword, user.passwordHash())) {
            recordLogin(user.userNo(), user.tenantId(), entry, false, "BAD_PWD");
            throw new IdentityAuthException(AuthFailure.BAD_CREDENTIALS);
        }
        List<String> roles = repository.findRoles(user.tenantId(), user.userNo());
        List<String> permissions = repository.findPermissions(user.tenantId(), user.userNo());
        if (roles.isEmpty()) {
            recordLogin(user.userNo(), user.tenantId(), entry, false, "NO_ROLE");
            throw new IdentityAuthException(AuthFailure.DISABLED);
        }
        recordLogin(user.userNo(), user.tenantId(), entry, true, null);
        return new AuthUser(user.userNo(), user.tenantId(), user.ownerType(),
                user.loginName(), roles, permissions, user.pwdMustChange());
    }

    @Override
    public void openSession(SessionCommand command) {
        repository.openSession(command);
    }

    /**
     * 登出/踢下线必须落服务端失效；只清 Cookie 不算登出。
     */
    @Override
    public void revokeSession(String sessionId, String reason) {
        repository.revokeSession(sessionId, reason);
    }

    @Override
    public boolean sessionActive(String sessionId) {
        return repository.sessionActive(sessionId);
    }

    /**
     * 刷新只更新会话哈希与过期时间，不改变角色/数据域/只读状态。
     */
    @Override
    public void refreshSession(String sessionId, String newTokenHash, Instant expireAt) {
        repository.refreshSession(sessionId, newTokenHash, expireAt);
    }

    @Override
    public MeView me(String userNo) {
        IdentityRepository.MeRecord record = repository.findMe(userNo)
                .orElseThrow(() -> new IdentityAuthException(AuthFailure.NOT_FOUND));
        return new MeView(record.userNo(), record.loginName(), record.tenantId(), record.ownerType());
    }

    @Override
    public int tokenVersion(String userNo) {
        return repository.findTokenVersion(userNo).orElse(0);
    }

    @Override
    public boolean tenantActive(String tenantId) {
        return repository.findLease(tenantId)
                .map(lease -> "ACTIVE".equals(lease.status()))
                .orElse(false);
    }

    @Override
    public void recordLogin(String userNo, String tenantId, String entry, String loginType,
                            boolean success, String failReason, String ip, String userAgent) {
        repository.recordLogin(userNo, tenantId, entry, loginType, success, failReason, ip, userAgent);
    }

    /**
     * 改密后 token_version +1 且撤销全部会话：旧令牌在下一次请求即被拒绝，不能只改密码。
     * 新密码用 DelegatingPasswordEncoder 写入 bcrypt，禁止明文/可逆存储。
     */
    @Override
    public void changePassword(String userNo, String oldPassword, String newPassword) {
        String current = repository.findPasswordHash(userNo)
                .orElseThrow(() -> new IdentityAuthException(AuthFailure.NOT_FOUND));
        if (oldPassword == null || !passwordEncoder.matches(oldPassword, current)) {
            throw new IdentityAuthException(AuthFailure.BAD_CREDENTIALS);
        }
        if (newPassword == null || newPassword.length() < 8) {
            throw new IllegalArgumentException("new password must be at least 8 characters");
        }
        repository.changePassword(userNo, passwordEncoder.encode(newPassword));
        repository.revokeUserSessions(userNo);
    }

    @Override
    public boolean verifyPassword(String userNo, String rawPassword) {
        return repository.findPasswordHash(userNo)
                .map(hash -> rawPassword != null && passwordEncoder.matches(rawPassword, hash))
                .orElse(false);
    }

    private void recordLogin(String userNo, String tenantId, Entry entry,
                             boolean success, String failReason) {
        // IP/UA 由入口层补齐；服务层只保证成功/失败与原因。
        repository.recordLogin(userNo, tenantId, entry == null ? "UNKNOWN" : entry.name(),
                "PWD", success, failReason, null, null);
    }
}
