package com.pay.milipay.identity.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.contracts.identity.AuthFailure;
import com.pay.milipay.contracts.identity.IdentityAuthException;
import com.pay.milipay.identity.mapper.LoginFailCounterMapper;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * F12 P1-5：登录前置判定按"lockedUntil 未过期 或 账号维度 failCount>=10"双条件；
 * 5 次→15 分钟锁，第 10 次→manual 锁（无 retry_after），manual 锁仅清计数可解。
 */
class LoginAttemptServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 12, 10, 0);

    /**
     * 内存版计数器：键为 userNo|ip，模拟 login_fail_counter 的 uk_1(user_no, ip)。
     * 包内可见，供同包服务层测试复用。
     */
    static final class InMemoryCounterMapper implements LoginFailCounterMapper {

        static final class Row {
            int failCount;
            LocalDateTime lockedUntil;
        }

        final Map<String, Row> rows = new HashMap<>();

        private static String key(String userNo, String ip) {
            return userNo + "|" + ip;
        }

        Row row(String userNo, String ip) {
            return rows.get(key(userNo, ip));
        }

        @Override
        public int bump(String tenantId, String userNo, String ip, LocalDateTime at) {
            rows.computeIfAbsent(key(userNo, ip), k -> new Row()).failCount++;
            return 1;
        }

        @Override
        public Integer failCount(String userNo, String ip) {
            Row row = rows.get(key(userNo, ip));
            return row == null ? null : row.failCount;
        }

        @Override
        public LocalDateTime lockedUntil(String userNo, String ip) {
            Row row = rows.get(key(userNo, ip));
            return row == null ? null : row.lockedUntil;
        }

        @Override
        public int markLocked(String userNo, String ip, LocalDateTime until) {
            rows.computeIfAbsent(key(userNo, ip), k -> new Row()).lockedUntil = until;
            return 1;
        }

        @Override
        public int resetForAccount(String userNo) {
            int cleared = 0;
            for (Map.Entry<String, Row> entry : rows.entrySet()) {
                if (entry.getKey().startsWith(userNo + "|")) {
                    entry.getValue().failCount = 0;
                    entry.getValue().lockedUntil = null;
                    cleared++;
                }
            }
            return cleared;
        }

        @Override
        public int resetForIp(String ip) {
            Row row = rows.get(LoginAttemptService.IP_DIMENSION_USER + "|" + ip);
            if (row == null) {
                return 0;
            }
            row.failCount = 0;
            row.lockedUntil = null;
            return 1;
        }
    }

    private InMemoryCounterMapper counter;
    private LoginAttemptService service;

    @BeforeEach
    void setUp() {
        counter = new InMemoryCounterMapper();
        service = new LoginAttemptService(counter);
    }

    @Test
    void fiveFailuresLock15Minutes() {
        for (int i = 0; i < 5; i++) {
            service.recordFailure("0", "admin", "10.0.0." + i, NOW);
        }

        assertThatThrownBy(() -> service.assertCanAttempt("admin", "9.9.9.9", NOW))
                .isInstanceOf(IdentityAuthException.class)
                .satisfies(e -> {
                    IdentityAuthException ex = (IdentityAuthException) e;
                    assertThat(ex.failure()).isEqualTo(AuthFailure.LOCKED);
                    assertThat(ex.retryAfterSeconds()).isEqualTo(900L);
                });
        assertThat(counter.row("admin", LoginAttemptService.ACCOUNT_DIMENSION_IP).lockedUntil)
                .isEqualTo(NOW.plusMinutes(15));
    }

    @Test
    void tenthFailureLocksUntilManualUnlockWithNoRetryAfter() {
        // 换 IP 击发，保证 manual 锁由账号维度触发（IP 维度不落永久锁）
        for (int i = 0; i < 10; i++) {
            service.recordFailure("0", "admin", "10.0.0." + i, NOW);
        }

        assertThatThrownBy(() -> service.assertCanAttempt("admin", "9.9.9.9", NOW))
                .isInstanceOf(IdentityAuthException.class)
                .satisfies(e -> {
                    IdentityAuthException ex = (IdentityAuthException) e;
                    assertThat(ex.failure()).isEqualTo(AuthFailure.LOCKED);
                    // 无 retry_after：对外提示"请联系管理员解锁"
                    assertThat(ex.retryAfterSeconds()).isZero();
                });
        // manual 锁的落库形态：fail_count>=10 且 locked_until=NULL
        assertThat(counter.row("admin", LoginAttemptService.ACCOUNT_DIMENSION_IP).failCount)
                .isEqualTo(10);
        assertThat(counter.row("admin", LoginAttemptService.ACCOUNT_DIMENSION_IP).lockedUntil)
                .isNull();
    }

    @Test
    void manualLockStillHeldAtFifteenFailuresAndAcrossTime() {
        for (int i = 0; i < 15; i++) {
            service.recordFailure("0", "admin", "10.0.0." + i, NOW);
        }

        // failCount=15 仍锁
        assertThatThrownBy(() -> service.assertCanAttempt("admin", "9.9.9.9", NOW))
                .isInstanceOf(IdentityAuthException.class)
                .satisfies(e -> assertThat(((IdentityAuthException) e).retryAfterSeconds())
                        .isZero());
        // manual 锁不允许时间自动解除
        assertThatThrownBy(() -> service.assertCanAttempt("admin", "9.9.9.9",
                NOW.plusDays(2)))
                .isInstanceOf(IdentityAuthException.class)
                .satisfies(e -> assertThat(((IdentityAuthException) e).retryAfterSeconds())
                        .isZero());
    }

    @Test
    void clearingCounterAllowsLoginAgain() {
        for (int i = 0; i < 10; i++) {
            service.recordFailure("0", "admin", "10.0.0." + i, NOW);
        }

        // 管理员解锁动作清计数（等价 resetForAccount 语义：fail_count/locked_until 归零）
        service.recordSuccess("admin");

        assertThatCode(() -> service.assertCanAttempt("admin", "9.9.9.9", NOW))
                .doesNotThrowAnyException();
        assertThat(counter.row("admin", LoginAttemptService.ACCOUNT_DIMENSION_IP).failCount)
                .isZero();
    }

    @Test
    void expiredWindowWithFailCount5to9AllowsRetryThenRelocks() {
        for (int i = 0; i < 5; i++) {
            service.recordFailure("0", "admin", "1.1.1.1", NOW);
        }

        // 15 分钟窗口过期 + failCount 5–9 → 可重试
        assertThatCode(() -> service.assertCanAttempt("admin", "1.1.1.1", NOW.plusMinutes(16)))
                .doesNotThrowAnyException();

        // 下一次失败续锁 15 分钟
        service.recordFailure("0", "admin", "1.1.1.1", NOW.plusMinutes(16));
        assertThatThrownBy(() -> service.assertCanAttempt("admin", "1.1.1.1", NOW.plusMinutes(16)))
                .isInstanceOf(IdentityAuthException.class)
                .satisfies(e -> assertThat(((IdentityAuthException) e).retryAfterSeconds())
                        .isEqualTo(900L));
    }

    @Test
    void nonexistentAccountIsCountedWithSameLockShape() {
        // 防枚举：不存在账号同样计数并锁定，响应同形（LOCKED）
        for (int i = 0; i < 5; i++) {
            service.recordFailure("T1", "ghost", "9.9.9.9", NOW);
        }

        assertThatThrownBy(() -> service.assertCanAttempt("ghost", "9.9.9.9", NOW))
                .isInstanceOf(IdentityAuthException.class)
                .satisfies(e -> {
                    IdentityAuthException ex = (IdentityAuthException) e;
                    assertThat(ex.failure()).isEqualTo(AuthFailure.LOCKED);
                    assertThat(ex.retryAfterSeconds()).isEqualTo(900L);
                });
    }

    @Test
    void ipDimensionKeepsRollingWindowWithoutPermanentBan() {
        // 同一 IP 撞 10 个账号：IP 维度 ≥10 仍是 15 分钟滚动锁，不产生无法解锁的永久封禁
        for (int i = 0; i < 10; i++) {
            service.recordFailure("0", "user" + i, "6.6.6.6", NOW);
        }

        assertThat(counter.row(LoginAttemptService.IP_DIMENSION_USER, "6.6.6.6").lockedUntil)
                .isEqualTo(NOW.plusMinutes(15));
        assertThatCode(() -> service.assertCanAttempt("fresh", "6.6.6.6", NOW.plusMinutes(16)))
                .doesNotThrowAnyException();
    }

    @Test
    void successClearsAccountDimensionOnly() {
        service.recordFailure("0", "admin", "1.1.1.1", NOW);
        service.recordFailure("0", "admin", "1.1.1.1", NOW);
        service.recordSuccess("admin");

        assertThat(counter.row("admin", LoginAttemptService.ACCOUNT_DIMENSION_IP).failCount)
                .isZero();
        assertThat(counter.row("admin", LoginAttemptService.ACCOUNT_DIMENSION_IP).lockedUntil)
                .isNull();
    }

    /** F12 P2：登录成功带 IP 时同步清零 IP 维度，防换账号重放时 IP 滚动锁仍在期。 */
    @Test
    void successWithIpClearsIpDimensionToo() {
        service.recordFailure("0", "admin", "1.1.1.1", NOW);
        service.recordFailure("0", "admin", "1.1.1.1", NOW);
        // IP 维度 5 次已达 15 分钟滚动锁
        service.recordFailure("0", "other", "1.1.1.1", NOW);
        service.recordFailure("0", "other", "1.1.1.1", NOW);
        service.recordFailure("0", "other", "1.1.1.1", NOW);
        service.recordFailure("0", "other", "1.1.1.1", NOW);
        service.recordFailure("0", "other", "1.1.1.1", NOW);

        service.recordSuccess("admin", "1.1.1.1");

        assertThat(counter.row(LoginAttemptService.IP_DIMENSION_USER, "1.1.1.1").failCount)
                .isZero();
        assertThat(counter.row(LoginAttemptService.IP_DIMENSION_USER, "1.1.1.1").lockedUntil)
                .isNull();
        // 账号维度照常清零
        assertThat(counter.row("admin", LoginAttemptService.ACCOUNT_DIMENSION_IP).failCount)
                .isZero();
    }

    /** F12 P2：旧单参重载（无 IP）只清账号维度，向后兼容不变。 */
    @Test
    void successWithoutIpKeepsIpDimension() {
        service.recordFailure("0", "admin", "1.1.1.1", NOW);
        service.recordSuccess("admin");

        assertThat(counter.row(LoginAttemptService.IP_DIMENSION_USER, "1.1.1.1").failCount)
                .isEqualTo(1);
    }
}
