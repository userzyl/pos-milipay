package com.pay.milipay.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/** §3.11.5 B-15：5 次锁 15 分钟 / 10 次锁至人工 / 账号+IP 双维度取较严。 */
class LoginLockPolicyTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 10, 0);

    @Test
    void fourFailuresDoNotLock() {
        LoginLockPolicy.Outcome outcome = LoginLockPolicy.evaluate(4, NOW);

        assertThat(outcome.locked()).isFalse();
        assertThat(outcome.lockedUntil()).isNull();
    }

    @Test
    void fiveFailuresLock15Minutes() {
        LoginLockPolicy.Outcome outcome = LoginLockPolicy.evaluate(5, NOW);

        assertThat(outcome.locked()).isTrue();
        assertThat(outcome.lockedUntil()).isEqualTo(NOW.plusMinutes(15));
        assertThat(outcome.manualOnly()).isFalse();
    }

    @Test
    void nineFailuresStillAutoLock() {
        LoginLockPolicy.Outcome outcome = LoginLockPolicy.evaluate(9, NOW);

        assertThat(outcome.locked()).isTrue();
        assertThat(outcome.manualOnly()).isFalse();
    }

    @Test
    void tenFailuresLockUntilManualUnlock() {
        LoginLockPolicy.Outcome outcome = LoginLockPolicy.evaluate(10, NOW);

        assertThat(outcome.locked()).isTrue();
        // 第 630 行"连续 10 次锁定至人工解锁"
        assertThat(outcome.lockedUntil()).isNull();
        assertThat(outcome.manualOnly()).isTrue();
    }

    @Test
    void accountDimensionAloneCanLock() {
        // 账号 5 次、IP 1 次 → 账号维度触发
        LoginLockPolicy.Outcome outcome = LoginLockPolicy.evaluateStrictest(5, 1, NOW);

        assertThat(outcome.locked()).isTrue();
        assertThat(outcome.lockedUntil()).isEqualTo(NOW.plusMinutes(15));
    }

    @Test
    void ipDimensionAloneCanLock() {
        // 账号 1 次、IP 5 次（同一出口撞多个账号）→ IP 维度触发
        LoginLockPolicy.Outcome outcome = LoginLockPolicy.evaluateStrictest(1, 5, NOW);

        assertThat(outcome.locked()).isTrue();
    }

    @Test
    void neitherDimensionReachedLocksNothing() {
        LoginLockPolicy.Outcome outcome = LoginLockPolicy.evaluateStrictest(3, 4, NOW);

        assertThat(outcome.locked()).isFalse();
    }

    @Test
    void manualLockWinsOverAutoLock() {
        // 账号 10 次（人工）、IP 5 次（15 分钟）→ 取较严 = 人工
        LoginLockPolicy.Outcome outcome = LoginLockPolicy.evaluateStrictest(10, 5, NOW);

        assertThat(outcome.manualOnly()).isTrue();
    }

    @Test
    void bothLockedTakesLaterExpiry() {
        // 构造两个都已锁定但解锁时刻不同的场景：账号 6 次 vs IP 5 次都用同一 +15 分钟，
        // 这里验证取"较晚"的逻辑不会取到 null
        LoginLockPolicy.Outcome outcome = LoginLockPolicy.evaluateStrictest(6, 5, NOW);

        assertThat(outcome.locked()).isTrue();
        assertThat(outcome.lockedUntil()).isNotNull();
    }

    @Test
    void stillLockedWithinWindow() {
        assertThat(LoginLockPolicy.stillLocked(NOW.plusMinutes(10), NOW)).isTrue();
    }

    @Test
    void notLockedAfterWindow() {
        assertThat(LoginLockPolicy.stillLocked(NOW.minusMinutes(1), NOW)).isFalse();
    }

    // ---- 登录前前置判定（precheck，F12 P1-5：manual 锁不看 locked_until 只看 fail_count）----

    @Test
    void precheckWithinWindowLocksWithRemainingSeconds() {
        LoginLockPolicy.Precheck pre = LoginLockPolicy.precheck(NOW.plusMinutes(10), 3, NOW);

        assertThat(pre.locked()).isTrue();
        assertThat(pre.retryAfterSeconds()).isEqualTo(600L);
        assertThat(pre.manual()).isFalse();
    }

    @Test
    void precheckExpiredWindowWithFailCount5to9AllowsRetry() {
        // failCount 5–9 区间的 15 分钟锁完全由 lockedUntil 驱动：窗口过期即可重试
        LoginLockPolicy.Precheck pre = LoginLockPolicy.precheck(NOW.minusMinutes(1), 7, NOW);

        assertThat(pre.locked()).isFalse();
    }

    @Test
    void precheckTenFailuresLocksUntilManualUnlock() {
        // locked_until=NULL 且 failCount>=10 即转人工锁：无自动解锁时刻，Retry-After=0
        LoginLockPolicy.Precheck pre = LoginLockPolicy.precheck(null, 10, NOW);

        assertThat(pre.locked()).isTrue();
        assertThat(pre.retryAfterSeconds()).isZero();
        assertThat(pre.manual()).isTrue();
    }

    @Test
    void precheckManualLockStillHeldAtFifteenFailures() {
        LoginLockPolicy.Precheck pre = LoginLockPolicy.precheck(null, 15, NOW);

        assertThat(pre.locked()).isTrue();
        assertThat(pre.manual()).isTrue();
    }

    @Test
    void precheckNineFailuresWithoutUntilDoesNotLock() {
        assertThat(LoginLockPolicy.precheck(null, 9, NOW).locked()).isFalse();
    }

    @Test
    void precheckValidUntilWinsOverManualCount() {
        // lockedUntil 仍在期内时按剩余时间提示；failCount>=10 只是 lockedUntil 失效后的兜底分支
        LoginLockPolicy.Precheck pre = LoginLockPolicy.precheck(NOW.plusMinutes(5), 12, NOW);

        assertThat(pre.locked()).isTrue();
        assertThat(pre.retryAfterSeconds()).isEqualTo(300L);
    }

    @Test
    void precheckNullUntilLowFailCountPasses() {
        assertThat(LoginLockPolicy.precheck(null, 4, NOW).locked()).isFalse();
    }
}
