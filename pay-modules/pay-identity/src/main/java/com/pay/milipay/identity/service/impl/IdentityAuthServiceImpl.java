package com.pay.milipay.identity.service.impl;

import com.pay.milipay.contracts.identity.AuthFailure;
import com.pay.milipay.identity.repository.IdentityRepository;
import com.pay.milipay.identity.service.*;
import com.pay.milipay.identity.*;
import com.pay.milipay.contracts.identity.AuthUser;
import com.pay.milipay.contracts.identity.Entry;
import com.pay.milipay.contracts.identity.IdentityApi;
import com.pay.milipay.contracts.identity.IdentityAuthException;
import com.pay.milipay.contracts.identity.MeView;
import com.pay.milipay.contracts.identity.SessionCommand;
import com.pay.milipay.identity.domain.MfaPolicy;
import com.pay.milipay.identity.domain.PasswordPolicy;
import com.pay.milipay.identity.domain.TotpVerifier;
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
public class IdentityAuthServiceImpl implements IdentityAuthService, IdentityApi {

    private final IdentityRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final com.pay.milipay.identity.service.LoginAttemptService loginAttemptService;

    /**
     * F12：是否强制平台岗绑定并开启 TOTP。默认 true（平台岗必须动态口令）；
     * 本地/联调如尚未为平台账号绑定密钥，可在 profile 显式配置 false，
     * 但生产必须保持 true，否则平台超管仅凭密码即可登录。
     */
    @org.springframework.beans.factory.annotation.Value("${pay.identity.mfa.enforce-platform:true}")
    private boolean enforcePlatformMfa;

    /** F08：服务商停用时级联停用名下账号；未装配（单测）时返回 0。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.identity.service.AccountLifecycleService>
            accountLifecycleServiceProvider;

    /** S09：安全事件日志契约（LogWriteApi 基础批）；未装配（单测）时跳过，写失败由实现方降级。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    /** F12：TOTP 密钥信封加密（pay-crypto）；未装配（单测）时按明文兼容。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.crypto.SecretCipher>
            secretCipherProvider;

    /** §3.11.5：密码历史（最近 3 次不得相同）；未装配（单测）时跳过历史比对。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.identity.mapper.AccountLifecycleMapper> lifecycleMapperProvider;

    /** §3.11.5：改密成功后写 password_history。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.identity.mapper.PasswordHistoryMapper> passwordHistoryProvider;

    public IdentityAuthServiceImpl(IdentityRepository repository, PasswordEncoder passwordEncoder,
                                   com.pay.milipay.identity.service.LoginAttemptService loginAttemptService) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.loginAttemptService = loginAttemptService;
    }

    /**
     * 密码认证。先用 tenant_code 解析租户，再在租户内查账号；无效 tenant_code 与账号不存在/
     * 密码错统一返回 BAD_CREDENTIALS，避免租户与账号枚举。同名账号可存在于不同租户，靠 tenant_code 区分。
     */
    @Override
    public AuthUser authenticate(String tenantCode, String loginName, String rawPassword, Entry entry) {
        return authenticate(tenantCode, loginName, rawPassword, entry, null, null);
    }

    @Override
    public AuthUser authenticate(String tenantCode, String loginName, String rawPassword, Entry entry,
                                 String clientIp, String mfaCode) {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        // F12：登录前先查锁定（含不存在的账号，保证响应同形）；锁定中任何入口都拒绝。
        loginAttemptService.assertCanAttempt(loginName, clientIp, now);
        String tenantId = repository.findTenantIdByCode(tenantCode).orElse(null);
        if (tenantId == null) {
            loginAttemptService.recordFailure("0", loginName, clientIp, now);
            recordLogin(null, null, entry, false, "NO_TENANT", clientIp);
            throw new IdentityAuthException(AuthFailure.BAD_CREDENTIALS);
        }
        List<IdentityRepository.UserRecord> users = repository.findUsers(tenantId, loginName);
        if (users.size() != 1) {
            loginAttemptService.recordFailure(tenantId, loginName, clientIp, now);
            recordLogin(null, null, entry, false, "NO_USER", clientIp);
            throw new IdentityAuthException(AuthFailure.BAD_CREDENTIALS);
        }
        IdentityRepository.UserRecord user = users.get(0);
        if (!"ACTIVE".equals(user.status())) {
            recordLogin(user.userNo(), user.tenantId(), entry, false, "LOCKED", clientIp);
            throw new IdentityAuthException(AuthFailure.DISABLED);
        }
        IdentityRepository.LeaseRecord lease = repository.findLease(user.tenantId()).orElse(null);
        if (lease == null || !"ACTIVE".equals(lease.status())) {
            recordLogin(user.userNo(), user.tenantId(), entry, false, "NO_TENANT", clientIp);
            throw new IdentityAuthException(AuthFailure.TENANT_SUSPENDED);
        }
        if (rawPassword == null || !passwordEncoder.matches(rawPassword, user.passwordHash())) {
            // F12 P1-6：计数键统一为 loginName——认证前置/不存在账号都按 loginName 计数，
            // 密码错若按 userNo 计数（种子 U0001≠admin），同账号的失败会散落两条计数行，永远锁不住。
            loginAttemptService.recordFailure(user.tenantId(), user.loginName(), clientIp, now);
            recordLogin(user.userNo(), user.tenantId(), entry, false, "BAD_PWD", clientIp);
            throw new IdentityAuthException(AuthFailure.BAD_CREDENTIALS);
        }
        List<String> roles = repository.findRoles(user.tenantId(), user.userNo());
        List<String> permissions = repository.findPermissions(user.tenantId(), user.userNo());
        if (roles.isEmpty()) {
            recordLogin(user.userNo(), user.tenantId(), entry, false, "NO_ROLE", clientIp);
            throw new IdentityAuthException(AuthFailure.DISABLED);
        }
        // F12：平台岗强制绑定 TOTP（开关打开时）；已开启 MFA 的账号必须校验动态码。
        MfaPolicy.Domain domain = MfaPolicy.domainOf(user.ownerType());
        if (enforcePlatformMfa && MfaPolicy.mandatory(domain)
                && (!user.mfaEnabled() || isBlank(user.mfaSecret()))) {
            recordLogin(user.userNo(), user.tenantId(), entry, false, "MFA_NOT_BOUND", clientIp);
            throw new IdentityAuthException(AuthFailure.MFA_REQUIRED);
        }
        if (user.mfaEnabled()) {
            if (isBlank(mfaCode)) {
                recordLogin(user.userNo(), user.tenantId(), entry, false, "MFA_REQUIRED", clientIp);
                throw new IdentityAuthException(AuthFailure.MFA_REQUIRED);
            }
            long epochSecond = java.time.Instant.now().getEpochSecond();
            if (!TotpVerifier.verifyOnce(user.userNo(), mfaSecretOf(user), mfaCode, epochSecond)) {
                // F12 P1-6：动态码错误同样按 loginName 计数，与前置/密码错同键。
                loginAttemptService.recordFailure(user.tenantId(), user.loginName(), clientIp, now);
                recordLogin(user.userNo(), user.tenantId(), entry, false, "MFA_CODE_INVALID", clientIp);
                throw new IdentityAuthException(AuthFailure.MFA_CODE_INVALID);
            }
        }
        // F12 P1-6/P2：成功清零按 loginName 键，且同步清 IP 维度计数。
        loginAttemptService.recordSuccess(user.loginName(), clientIp);
        recordLogin(user.userNo(), user.tenantId(), entry, true, null, clientIp);
        String spNo = "SP".equals(user.ownerType()) && user.ownerNo() != null
                && !user.ownerNo().isBlank() ? user.ownerNo() : null;
        // §3.11.5：平台岗 90 天强制更换；到期或从未改密都置 mustChange，首登即进入改密页
        boolean mustChange = user.pwdMustChange()
                || PasswordPolicy.expired(user.passwordChangedAt(),
                        MfaPolicy.Domain.PLATFORM == MfaPolicy.domainOf(user.ownerType()));
        return new AuthUser(user.userNo(), user.tenantId(), user.ownerType(), spNo,
                user.loginName(), roles, permissions, mustChange);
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

    /**
     * 会话有效 = 未吊销 + 未过期 + 令牌哈希/版本与会话登记一致。
     * 刷新轮换后旧令牌哈希不再匹配，下一次请求即失效（F15 G1）。
     */
    @Override
    public boolean sessionActive(String sessionId, String tokenHash, int tokenVersion) {
        return repository.sessionActive(sessionId, tokenHash, tokenVersion);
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
    public java.util.List<String> permissionsOf(String tenantId, String userNo) {
        return repository.findPermissions(tenantId, userNo);
    }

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
     *
     * <p>§3.11.5（第 629 行）密码策略在本方法内强制：≥10 位 + 三类字符；
     * 历史比对（不得与最近 3 次相同）由 {@link #changePasswordWithHistory} 承担，
     * 因为本接口拿不到历史哈希所需的仓储能力。</p>
     */
    @Override
    public void changePassword(String userNo, String oldPassword, String newPassword) {
        String current = repository.findPasswordHash(userNo)
                .orElseThrow(() -> new IdentityAuthException(AuthFailure.NOT_FOUND));
        if (oldPassword == null || !passwordEncoder.matches(oldPassword, current)) {
            throw new IdentityAuthException(AuthFailure.BAD_CREDENTIALS);
        }
        // 第 629 行：长度 ≥10 + 至少三类字符（原实现只判 8 位，且不判复杂度）
        PasswordPolicy.assertStrength(newPassword);
        // 第 629 行：不得与最近 3 次相同。历史读取/写入未装配（单测）时跳过，不伪造。
        com.pay.milipay.identity.mapper.AccountLifecycleMapper lifecycle =
                lifecycleMapperProvider == null ? null : lifecycleMapperProvider.getIfAvailable();
        if (lifecycle != null) {
            java.util.List<String> history = lifecycle.findRecentPasswordHashes(
                    userNo, PasswordPolicy.HISTORY_DEPTH);
            boolean reused = PasswordPolicy.trimHistory(history).stream()
                    .anyMatch(hash -> hash != null && passwordEncoder.matches(newPassword, hash));
            PasswordPolicy.assertNotInHistory(reused);
        }
        String encoded = passwordEncoder.encode(newPassword);
        repository.changePassword(userNo, encoded);
        repository.revokeUserSessions(userNo);
        recordPasswordHistory(userNo, encoded, "CHANGE");
    }

    /** 改密/重置后写入密码历史；失败不阻断主流程（历史缺失只影响下次复用判定）。 */
    private void recordPasswordHistory(String userNo, String encodedHash, String reason) {
        com.pay.milipay.identity.mapper.PasswordHistoryMapper historyMapper =
                passwordHistoryProvider == null ? null : passwordHistoryProvider.getIfAvailable();
        if (historyMapper == null) {
            return;
        }
        try {
            com.pay.milipay.identity.repository.model.PasswordHistoryPO po =
                    new com.pay.milipay.identity.repository.model.PasswordHistoryPO();
            po.tenantId = repository.findMe(userNo)
                    .map(IdentityRepository.MeRecord::tenantId)
                    .orElse("0");
            po.userNo = userNo;
            po.passwordHash = encodedHash;
            po.setBy = userNo;
            po.reason = reason;
            historyMapper.insert(po);
        } catch (RuntimeException ignored) {
            // 历史表写入失败不回滚改密：主路径优先，缺一条历史不改变"已改密"事实
        }
    }

    /**
     * 带历史比对与密码历史留档的改密（§3.11.5 "不得与最近 3 次相同"）。
     *
     * @param history      最近若干条历史哈希（新→旧）；为空表示首次改密
     * @param onHistorySet 写入新历史条目的回调（落 {@code password_history}）
     */
    public void changePasswordWithHistory(String userNo, String oldPassword, String newPassword,
                                          java.util.List<String> history,
                                          java.util.function.Consumer<String> onHistorySet) {
        String current = repository.findPasswordHash(userNo)
                .orElseThrow(() -> new IdentityAuthException(AuthFailure.NOT_FOUND));
        if (oldPassword == null || !passwordEncoder.matches(oldPassword, current)) {
            throw new IdentityAuthException(AuthFailure.BAD_CREDENTIALS);
        }
        PasswordPolicy.assertStrength(newPassword);
        boolean reused = history != null && PasswordPolicy
                .trimHistory(history).stream()
                .anyMatch(hash -> hash != null && passwordEncoder.matches(newPassword, hash));
        PasswordPolicy.assertNotInHistory(reused);
        String encoded = passwordEncoder.encode(newPassword);
        repository.changePassword(userNo, encoded);
        repository.revokeUserSessions(userNo);
        if (onHistorySet != null) {
            onHistorySet.accept(encoded);
        }
    }

    @Override
    public boolean verifyPassword(String userNo, String rawPassword) {
        return repository.findPasswordHash(userNo)
                .map(hash -> rawPassword != null && passwordEncoder.matches(rawPassword, hash))
                .orElse(false);
    }

    @Override
    public java.util.List<String> rolesOf(String tenantId, String userNo) {
        if (tenantId == null || userNo == null) {
            return java.util.List.of();
        }
        return repository.findRoles(tenantId, userNo);
    }

    @Override
    public void revokeOtherSessions(String userNo, String keepSessionId, String reason) {
        repository.revokeOtherSessions(userNo, keepSessionId, reason);
    }

    @Override
    public java.util.List<java.util.Map<String, Object>> activeSessions(String userNo) {
        return repository.activeSessions(userNo);
    }

    @Override
    public int disableOwnerAccounts(String tenantId, String ownerType, String ownerNo,
                                    String reason, String operator) {
        if (tenantId == null || tenantId.isBlank() || ownerType == null
                || ownerType.isBlank() || ownerNo == null || ownerNo.isBlank()) {
            return 0;
        }
        com.pay.milipay.identity.service.AccountLifecycleService lifecycle =
                accountLifecycleServiceProvider == null
                        ? null : accountLifecycleServiceProvider.getIfAvailable();
        if (lifecycle == null) {
            return 0;
        }
        int count = 0;
        for (String userNo : repository.findUserNosByOwner(tenantId, ownerType, ownerNo)) {
            // 单个账号因交接未完成被拒时向上抛，避免“服务商已停用但账号还能登录”。
            lifecycle.disable(tenantId, userNo, reason, operator);
            count++;
        }
        return count;
    }

    /** F12：读取 TOTP 密钥；信封加密格式（v1.*）按用户租户解密，历史明文原样兼容。 */
    private String mfaSecretOf(IdentityRepository.UserRecord user) {
        String secret = user.mfaSecret();
        if (secret == null || secret.isBlank() || !secret.startsWith("v1.")) {
            return secret;
        }
        com.pay.milipay.crypto.SecretCipher cipher = secretCipherProvider == null
                ? null : secretCipherProvider.getIfAvailable();
        if (cipher == null) {
            return secret;
        }
        try {
            return cipher.decrypt(user.tenantId(), secret);
        } catch (RuntimeException e) {
            // 解密失败按无效密钥处理（登录会拒绝），不把密文当作 Base32 密钥使用。
            return null;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private void recordLogin(String userNo, String tenantId, Entry entry,
                             boolean success, String failReason, String clientIp) {
        // F12 P2：密码登录 login_log 落 IP（authenticate 入参 clientIp 从控制器可信首跳取）。
        // UA 在服务层取不到，保持 null；取不到 IP（如内部调用）传 null，不做推断。
        repository.recordLogin(userNo, tenantId, entry == null ? "UNKNOWN" : entry.name(),
                "PWD", success, failReason, clientIp, null);
        if (!success) {
            // S09 / §15.6：认证失败写安全事件（AUTH_FAILURE，轻量字段）；未装配跳过、失败降级
            com.pay.milipay.contracts.govern.LogWriteApi writer = logWriteApiProvider == null
                    ? null : logWriteApiProvider.getIfAvailable();
            if (writer != null) {
                writer.appendSecurityEventLog(
                        new com.pay.milipay.contracts.govern.LogWriteApi.SecurityEventLogEntry(
                                "AUTH_FAILURE", "P1", userNo, tenantId,
                                "认证失败：" + (failReason == null ? "UNKNOWN" : failReason)
                                        + "，入口 " + (entry == null ? "UNKNOWN" : entry.name()),
                                com.pay.milipay.common.trace.TraceContext.traceId()));
            }
        }
    }
}
