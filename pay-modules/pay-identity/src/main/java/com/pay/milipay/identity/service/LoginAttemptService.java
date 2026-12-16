package com.pay.milipay.identity.service;

import com.pay.milipay.identity.domain.LoginLockPolicy;
import com.pay.milipay.identity.mapper.LoginFailCounterMapper;
import java.time.LocalDateTime;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * §3.11.5（第 630 行）登录尝试编排：双维度计数 + 锁定判定。
 *
 * <p>把"计数"和"判定"放进同一条链路，是因为分开实现时最容易出现
 * "记了失败次数但登录前不查"或"查了但不记"两种漏法。</p>
 *
 * <p>常量 {@code ACCOUNT_DIMENSION_IP} 是账号维度的 IP 占位行标识，
 * 与迁移 V58 的注释一致。账号维度计数行的 {@code user_no} 即"账号维度计数键"：
 * 密码路径与短信路径统一传 loginName（F12 P1-6，键不一致会让同账号的失败散落多条计数行），
 * 认证前置对不存在账号也按该键计数（防枚举口径不变）。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.identity", name = "enabled", havingValue = "true")
public class LoginAttemptService {

    /** 账号维度共用行：{@code ip} 写这个值。 */
    public static final String ACCOUNT_DIMENSION_IP = "*";
    /** IP 维度共用行：{@code user_no} 写这个值。 */
    public static final String IP_DIMENSION_USER = "*";

    private final LoginFailCounterMapper counterMapper;

    /** S09：安全事件日志契约（LogWriteApi 基础批）；未装配（单测）时跳过，写失败由实现方降级。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.beans.factory.ObjectProvider<
            com.pay.milipay.contracts.govern.LogWriteApi> logWriteApiProvider;

    public LoginAttemptService(LoginFailCounterMapper counterMapper) {
        this.counterMapper = counterMapper;
    }

    /**
     * 登录前校验：锁定期内一律拒绝，包括短信登录。
     *
     * <p>F12 P1-5：判定同时看 {@code lockedUntil} 与累计失败次数——
     * manual 锁（连续 ≥10 次转人工）在库里就是 {@code locked_until=NULL 且 fail_count>=10}，
     * 只看 lockedUntil 会把转人工锁漏判成"未锁"。failCount 在 5–9 区间的 15 分钟锁
     * 仍完全由 {@code lockedUntil} 驱动，窗口过期即可重试。</p>
     *
     * @param userNo 账号维度计数键（密码/短信路径统一传 loginName）
     * @param ip     来源 IP，可为 null（跳过 IP 维度）
     * @throws com.pay.milipay.contracts.identity.IdentityAuthException 锁定中
     */
    public void assertCanAttempt(String userNo, String ip, LocalDateTime now) {
        if (userNo == null || userNo.isBlank()) {
            return;
        }
        LoginLockPolicy.Precheck account = LoginLockPolicy.precheck(
                counterMapper.lockedUntil(userNo, ACCOUNT_DIMENSION_IP),
                valueOf(counterMapper.failCount(userNo, ACCOUNT_DIMENSION_IP)), now);
        if (account.locked()) {
            auditLocked(userNo, null, "账号维度", account.retryAfterSeconds());
            throwLocked(account.retryAfterSeconds());
        }
        if (ip != null && !ip.isBlank()) {
            // IP 维度没有人工解锁链路，只按 lockedUntil（15 分钟滚动锁）判定，
            // 不做 ≥10 永久封禁，避免共享出口 IP 被锁死后无法解封（见 LoginLockPolicy.evaluateIp）。
            LoginLockPolicy.Precheck byIp = LoginLockPolicy.precheck(
                    counterMapper.lockedUntil(IP_DIMENSION_USER, ip), 0, now);
            if (byIp.locked()) {
                auditLocked(userNo, ip, "IP 维度", byIp.retryAfterSeconds());
                throwLocked(byIp.retryAfterSeconds());
            }
        }
    }

    /** S09 / §15.6：登录锁定写安全事件（AUTH_LOCKED，轻量字段）；未装配跳过、失败降级。 */
    private void auditLocked(String userNo, String ip, String dimension, long retryAfterSeconds) {
        com.pay.milipay.contracts.govern.LogWriteApi writer = logWriteApiProvider == null
                ? null : logWriteApiProvider.getIfAvailable();
        if (writer == null) {
            return;
        }
        writer.appendSecurityEventLog(
                new com.pay.milipay.contracts.govern.LogWriteApi.SecurityEventLogEntry(
                        "AUTH_LOCKED", "P1", userNo, null,
                        "登录锁定（" + dimension + "）：锁定期内拒绝"
                                + (ip == null ? "" : "，IP " + ip)
                                + (retryAfterSeconds <= 0 ? "，需人工解锁" : "，剩余 " + retryAfterSeconds + "s"),
                        com.pay.milipay.common.trace.TraceContext.traceId()));
    }

    /**
     * 记一次失败并按双维度取较严判定是否锁定。
     *
     * <p>F12 P1-5：两个维度各按自己的判定落库——账号维度 ≥10 落 manual
     * （{@code locked_until=NULL}），IP 维度只落 15 分钟滚动锁（{@link LoginLockPolicy#evaluateIp}），
     * 避免把账号维度的 manual NULL 写到 IP 行、抹掉 IP 行仍在期内的滚动锁。
     * 返回值仍为合并口径（{@link LoginLockPolicy#evaluateStrictest}，取较严）。</p>
     *
     * @param tenantId 计数行归属主体
     * @param userNo   账号维度计数键（密码/短信路径统一传 loginName）
     * @param ip       来源 IP，可为 null（按 unknown 落 IP 维度）
     * @return 判定结果（含是否锁定与解锁时刻）
     */
    public LoginLockPolicy.Outcome recordFailure(String tenantId, String userNo, String ip,
                                                 LocalDateTime now) {
        if (userNo == null || userNo.isBlank()) {
            return new LoginLockPolicy.Outcome(0, null, false, null);
        }
        String effectiveIp = ip == null || ip.isBlank() ? "unknown" : ip;
        counterMapper.bump(tenantId, userNo, ACCOUNT_DIMENSION_IP, now);
        counterMapper.bump(tenantId, IP_DIMENSION_USER, effectiveIp, now);
        int accountCount = valueOf(counterMapper.failCount(userNo, ACCOUNT_DIMENSION_IP));
        int ipCount = valueOf(counterMapper.failCount(IP_DIMENSION_USER, effectiveIp));
        LoginLockPolicy.Outcome account = LoginLockPolicy.evaluate(accountCount, now);
        LoginLockPolicy.Outcome byIp = LoginLockPolicy.evaluateIp(ipCount, now);
        if (account.locked()) {
            counterMapper.markLocked(userNo, ACCOUNT_DIMENSION_IP, account.lockedUntil());
        }
        if (byIp.locked()) {
            counterMapper.markLocked(IP_DIMENSION_USER, effectiveIp, byIp.lockedUntil());
        }
        return LoginLockPolicy.evaluateStrictest(accountCount, ipCount, now);
    }

    /**
     * 登录成功：清零该账号维度（{@code user_no} 计数键的 fail_count 与 locked_until），
     * 允许下一个正常用户继续登录。入参键与 {@link #recordFailure} 保持同键（loginName）。
     */
    public void recordSuccess(String userNo) {
        recordSuccess(userNo, null);
    }

    /**
     * F12 P2：登录成功同时清零账号维度与 IP 维度计数——只清账号维度会让同 IP 的
     * 失败行继续累积，换账号重放时 IP 15 分钟滚动锁仍在期。IP 为空（取不到来源）
     * 时只清账号维度，与旧口径一致。
     */
    public void recordSuccess(String userNo, String ip) {
        if (userNo != null && !userNo.isBlank()) {
            counterMapper.resetForAccount(userNo);
        }
        if (ip != null && !ip.isBlank()) {
            counterMapper.resetForIp(ip);
        }
    }

    private static void throwLocked(long retryAfterSeconds) {
        // F12：锁定中一律拒绝（含短信登录），对外只给剩余秒数，不暴露账号是否存在。
        // retryAfterSeconds<=0 即锁至人工解锁，入口层文案为"请联系管理员解锁"。
        throw new com.pay.milipay.contracts.identity.IdentityAuthException(
                com.pay.milipay.contracts.identity.AuthFailure.LOCKED, retryAfterSeconds);
    }

    private static int valueOf(Integer value) {
        return value == null ? 0 : value;
    }
}
