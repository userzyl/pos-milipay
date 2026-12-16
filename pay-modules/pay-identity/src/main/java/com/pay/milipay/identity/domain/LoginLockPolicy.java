package com.pay.milipay.identity.domain;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * §3.11.5（第 630 行）失败锁定：连续 5 次锁 15 分钟；连续 10 次锁至人工解锁；
 * <b>锁定计数按"账号 + IP"双维度</b>。
 *
 * <p>"双维度"不是"两选一"：账号维度拦住"换 IP 撞同一账号"，IP 维度拦住"同一出口撞多个账号"。
 * 两个维度各自计数，<b>取较严</b>——任一层触发就锁，不能等两层同时触发。</p>
 *
 * <p>"锁至人工解锁"的落地方式：{@code lockedUntil} 为 {@code null} 且原因非空，
 * 表示无限期锁定，只能由管理员解锁（第 594 行"人工锁定只能人工解锁并留痕"）。
 * 因此登录前判定不能只看 {@code locked_until}——manual 锁在库里就是
 * {@code locked_until=NULL 且 fail_count>=10}，只看时间会把转人工锁漏判成"未锁"，
 * 必须以"账号维度累计失败次数 ≥ {@link #MANUAL_LOCK_THRESHOLD}"为准（P1-5）。</p>
 */
public final class LoginLockPolicy {

    /** 自动锁定阈值（次）。 */
    public static final int AUTO_LOCK_THRESHOLD = 5;
    /** 自动锁定时长（分钟）。 */
    public static final int AUTO_LOCK_MINUTES = 15;
    /** 升级为人工解锁的阈值（次）。 */
    public static final int MANUAL_LOCK_THRESHOLD = 10;

    /** 锁定原因。 */
    public enum LockReason {
        /** 失败次数触发的自动锁。 */
        FAIL_COUNT,
        /** 风控命中。 */
        RISK,
        /** 管理员人工锁定。 */
        MANUAL
    }

    /**
     * 一次失败后的判定结果。
     *
     * @param failCount   该维度累计失败次数
     * @param lockedUntil 自动解锁时刻；{@code null} 且 {@code locked} 为真表示锁至人工
     * @param locked      是否进入锁定
     * @param reason      锁定原因
     */
    public record Outcome(int failCount, LocalDateTime lockedUntil, boolean locked,
                          LockReason reason) {

        public boolean manualOnly() {
            return locked && lockedUntil == null;
        }
    }

    /**
     * 登录前前置判定的结论。
     *
     * @param locked            是否拒绝本次登录
     * @param retryAfterSeconds 剩余解锁秒数；{@code <= 0} 表示无自动解锁时刻（锁至人工，
     *                          对外文案为"请联系管理员解锁"，Retry-After: 0）
     */
    public record Precheck(boolean locked, long retryAfterSeconds) {

        /** 锁至人工解锁（无自动解锁时刻）。 */
        public boolean manual() {
            return locked && retryAfterSeconds <= 0;
        }
    }

    private LoginLockPolicy() {
    }

    /**
     * 按单个维度的失败次数判定（账号维度口径）。
     *
     * @param failCount 该维度累计失败次数（含本次）
     * @param now       当前时刻
     */
    public static Outcome evaluate(int failCount, LocalDateTime now) {
        if (failCount >= MANUAL_LOCK_THRESHOLD) {
            // 第 630 行：连续 10 次锁定至人工解锁
            return new Outcome(failCount, null, true, LockReason.FAIL_COUNT);
        }
        if (failCount >= AUTO_LOCK_THRESHOLD) {
            // 第 630 行：连续 5 次锁定 15 分钟
            return new Outcome(failCount, now.plusMinutes(AUTO_LOCK_MINUTES), true,
                    LockReason.FAIL_COUNT);
        }
        return new Outcome(failCount, null, false, null);
    }

    /**
     * IP 维度判定：与账号维度同样的 5 次/15 分钟，但<b>不落"锁至人工"的永久锁</b>——
     * 解锁端点按账号（userNo）解锁，IP 没有人工解锁链路，若 ≥10 转永久锁，
     * 共享出口 IP（办公 NAT）会被锁死后无法解封。故 IP 维度 ≥10 仍维持 15 分钟滚动锁，
     * 每次失败自动续期（P1-5 修复的边界取舍，理由见实现处注释）。
     *
     * @param ipFailCount IP 维度累计失败次数（含本次）
     * @param now         当前时刻
     */
    public static Outcome evaluateIp(int ipFailCount, LocalDateTime now) {
        if (ipFailCount >= AUTO_LOCK_THRESHOLD) {
            return new Outcome(ipFailCount, now.plusMinutes(AUTO_LOCK_MINUTES), true,
                    LockReason.FAIL_COUNT);
        }
        return new Outcome(ipFailCount, null, false, null);
    }

    /**
     * 双维度取较严：两个维度各算一次，任一层锁定即锁定；两层都锁时取"更晚解锁 / 人工锁优先"。
     *
     * @param accountFailCount 账号维度失败次数
     * @param ipFailCount      IP 维度失败次数
     * @param now              当前时刻
     */
    public static Outcome evaluateStrictest(int accountFailCount, int ipFailCount,
                                            LocalDateTime now) {
        Outcome account = evaluate(accountFailCount, now);
        Outcome ip = evaluate(ipFailCount, now);
        if (!account.locked() && !ip.locked()) {
            return new Outcome(Math.max(accountFailCount, ipFailCount), null, false, null);
        }
        if (account.manualOnly() || ip.manualOnly()) {
            // 任一层要求人工解锁，整体即人工锁定——降级成 15 分钟会把爆破窗口重新打开
            return new Outcome(Math.max(accountFailCount, ipFailCount), null, true,
                    LockReason.FAIL_COUNT);
        }
        LocalDateTime later = account.locked() && ip.locked()
                ? (account.lockedUntil().isAfter(ip.lockedUntil())
                        ? account.lockedUntil() : ip.lockedUntil())
                : (account.locked() ? account.lockedUntil() : ip.lockedUntil());
        return new Outcome(Math.max(accountFailCount, ipFailCount), later, true,
                LockReason.FAIL_COUNT);
    }

    /** 是否仍处于锁定期内。锁定期已过则允许重试并重置计数。 */
    public static boolean stillLocked(LocalDateTime lockedUntil, LocalDateTime now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    /**
     * 登录前前置判定（登录主路径唯一入口，含短信登录——第 594 行禁止"锁定期间通过短信登录绕过"）：
     * <ol>
     *   <li>{@code lockedUntil} 未过期 → 自动锁生效，给剩余秒数；</li>
     *   <li>累计失败次数 ≥ {@link #MANUAL_LOCK_THRESHOLD} → 转人工锁（无自动解锁时刻，
     *       {@code retryAfterSeconds=0}，仅管理员解锁动作可清）；</li>
     *   <li>其余放行——failCount 在 5–9 区间的 15 分钟锁完全由 {@code lockedUntil} 驱动，
     *       窗口过期即可重试，下一次失败再续锁。</li>
     * </ol>
     *
     * @param lockedUntil 该维度已落库的锁定到期时刻（可为 null）
     * @param failCount   该维度累计失败次数
     * @param now         当前时刻
     */
    public static Precheck precheck(LocalDateTime lockedUntil, int failCount,
                                    LocalDateTime now) {
        if (stillLocked(lockedUntil, now)) {
            long seconds = Math.max(1L, Duration.between(now, lockedUntil).getSeconds());
            return new Precheck(true, seconds);
        }
        if (failCount >= MANUAL_LOCK_THRESHOLD) {
            // 第 630 行：连续 10 次锁定至人工解锁，不允许时间自动解除
            return new Precheck(true, 0L);
        }
        return new Precheck(false, 0L);
    }
}
