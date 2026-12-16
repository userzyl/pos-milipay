package com.pay.milipay.identity.service;

import com.pay.milipay.identity.*;
import com.pay.milipay.identity.service.*;
import com.pay.milipay.identity.repository.*;

import com.pay.milipay.identity.service.SmsAuthService;
import com.pay.milipay.identity.service.impl.SmsAuthServiceImpl;

import com.pay.milipay.identity.repository.IdentityRepository;

import com.pay.milipay.identity.service.IdentityAuthService;

import com.pay.milipay.identity.service.impl.IdentityAuthServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.contracts.identity.AuthFailure;
import com.pay.milipay.contracts.identity.AuthUser;
import com.pay.milipay.contracts.identity.Entry;
import com.pay.milipay.contracts.identity.IdentityAuthException;
import com.pay.milipay.contracts.identity.SessionCommand;
import com.pay.milipay.identity.domain.TotpVerifier;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

class IdentityAuthServiceTest {

    private FakeRepository repository;
    private PasswordEncoder encoder;
    private com.pay.milipay.identity.service.LoginAttemptService attemptService;
    private IdentityAuthService service;

    @BeforeEach
    void setUp() {
        repository = new FakeRepository();
        encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        com.pay.milipay.identity.service.LoginAttemptService attempts =
                org.mockito.Mockito.mock(com.pay.milipay.identity.service.LoginAttemptService.class);
        service = new IdentityAuthServiceImpl(repository, encoder, attempts);
        attemptService = attempts;
    }

    @Test
    void lockedAccountIsRejectedWithRetrySeconds() {
        org.mockito.Mockito.doThrow(new IdentityAuthException(
                        com.pay.milipay.contracts.identity.AuthFailure.LOCKED, 900L))
                .when(attemptService).assertCanAttempt(
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());

        assertThatThrownBy(() -> service.authenticate("PLATFORM", "admin", "ChangeMe123!", Entry.MGMT))
                .isInstanceOf(IdentityAuthException.class)
                .satisfies(e -> {
                    IdentityAuthException ex = (IdentityAuthException) e;
                    assertThat(ex.failure())
                            .isEqualTo(com.pay.milipay.contracts.identity.AuthFailure.LOCKED);
                    assertThat(ex.retryAfterSeconds()).isEqualTo(900L);
                });
        org.mockito.Mockito.verify(attemptService, org.mockito.Mockito.never())
                .recordSuccess(org.mockito.ArgumentMatchers.any(),
                        org.mockito.ArgumentMatchers.any());
    }

    @Test
    void valid_credentials_return_roles_and_permissions() {
        AuthUser user = service.authenticate("PLATFORM", "admin", "ChangeMe123!", Entry.MGMT);
        assertThat(user.userNo()).isEqualTo("U0001");
        assertThat(user.roles()).containsExactly("ADMIN");
        assertThat(user.permissions()).contains("trade.order.read");
        assertThat(repository.logins).hasSize(1);
        assertThat(repository.logins.get(0)).contains("SUCCESS");
    }

    /** F12 P2：密码登录 login_log 必须带 IP（控制器可信首跳传入；带 IP 重载贯通到仓储）。 */
    @Test
    void password_login_records_client_ip_in_login_log() {
        service.authenticate("PLATFORM", "admin", "ChangeMe123!", Entry.MGMT, "10.1.2.3", null);
        assertThat(repository.logins.get(0)).contains("ip=10.1.2.3");

        // 入口未取到 IP（内部调用）时落 null，不推断、不伪造。
        service.authenticate("PLATFORM", "admin", "ChangeMe123!", Entry.MGMT);
        assertThat(repository.logins.get(1)).contains("ip=null");
    }

    /** F12 P2：登录成功时 IP 维度计数同步清零（recordSuccess 双参重载贯通）。 */
    @Test
    void success_clears_ip_dimension_counter() {
        service.authenticate("PLATFORM", "admin", "ChangeMe123!", Entry.MGMT, "10.1.2.3", null);
        org.mockito.Mockito.verify(attemptService).recordSuccess(
                org.mockito.ArgumentMatchers.eq("admin"), org.mockito.ArgumentMatchers.eq("10.1.2.3"));
    }

    @Test
    void wrong_password_is_rejected_without_enumeration() {
        assertThatThrownBy(() -> service.authenticate("PLATFORM", "admin", "bad", Entry.MGMT))
                .isInstanceOf(IdentityAuthException.class)
                .extracting(e -> ((IdentityAuthException) e).failure())
                .isEqualTo(AuthFailure.BAD_CREDENTIALS);
        assertThatThrownBy(() -> service.authenticate("PLATFORM", "nobody", "x", Entry.MGMT))
                .isInstanceOf(IdentityAuthException.class);
    }

    @Test
    void unknown_tenant_code_is_rejected_without_fallback() {
        assertThatThrownBy(() -> service.authenticate("NOPE", "admin", "ChangeMe123!", Entry.MGMT))
                .isInstanceOf(IdentityAuthException.class)
                .extracting(e -> ((IdentityAuthException) e).failure())
                .isEqualTo(AuthFailure.BAD_CREDENTIALS);
    }

    @Test
    void fiveFailuresOnRealAccountLockTheSixthAttemptByLoginName() {
        // F12 P1-6：真实账号 loginName=admin ≠ userNo=U0001（种子 V20261204100900）。
        // 密码错路径若按 userNo 计数，失败散落两条计数行，同账号永远锁不住；
        // 统一 loginName 后第 6 次请求必须被同形 AUTH_LOCKED 拒绝。
        LoginAttemptServiceTest.InMemoryCounterMapper counter =
                new LoginAttemptServiceTest.InMemoryCounterMapper();
        service = new IdentityAuthServiceImpl(repository, encoder,
                new com.pay.milipay.identity.service.LoginAttemptService(counter));

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> service.authenticate("PLATFORM", "admin", "bad", Entry.MGMT))
                    .extracting(e -> ((IdentityAuthException) e).failure())
                    .isEqualTo(AuthFailure.BAD_CREDENTIALS);
        }
        // 计数落在 loginName 键上，userNo 键无计数行
        assertThat(counter.row("admin", "*").failCount).isEqualTo(5);
        assertThat(counter.row("U0001", "*")).isNull();

        assertThatThrownBy(() -> service.authenticate("PLATFORM", "admin", "ChangeMe123!", Entry.MGMT))
                .isInstanceOf(IdentityAuthException.class)
                .satisfies(e -> {
                    IdentityAuthException ex = (IdentityAuthException) e;
                    assertThat(ex.failure()).isEqualTo(AuthFailure.LOCKED);
                    assertThat(ex.retryAfterSeconds()).isGreaterThan(0L);
                });
    }

    @Test
    void unknownAccountFailuresStillLockWithSameShape() {
        // 防枚举：不存在账号的失败同样按 loginName 计数并锁定，第 6 次响应同形 LOCKED
        LoginAttemptServiceTest.InMemoryCounterMapper counter =
                new LoginAttemptServiceTest.InMemoryCounterMapper();
        service = new IdentityAuthServiceImpl(repository, encoder,
                new com.pay.milipay.identity.service.LoginAttemptService(counter));

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> service.authenticate("PLATFORM", "nobody", "x", Entry.MGMT))
                    .extracting(e -> ((IdentityAuthException) e).failure())
                    .isEqualTo(AuthFailure.BAD_CREDENTIALS);
        }
        assertThatThrownBy(() -> service.authenticate("PLATFORM", "nobody", "x", Entry.MGMT))
                .isInstanceOf(IdentityAuthException.class)
                .satisfies(e -> assertThat(((IdentityAuthException) e).failure())
                        .isEqualTo(AuthFailure.LOCKED));
    }

    @Test
    void same_login_name_is_isolated_by_tenant_code() {
        assertThat(service.authenticate("PLATFORM", "admin", "ChangeMe123!", Entry.MGMT).tenantId())
                .isEqualTo("0");
        assertThat(service.authenticate("DEMO", "admin", "ChangeMe123!", Entry.MGMT).tenantId())
                .isEqualTo("T0002");
    }

    @Test
    void sp_admin_login_resolves_sp_role_template_permissions() {
        AuthUser user = service.authenticate("SPDEMO", "spadmin", "SpPass123!", Entry.PARTNER);
        assertThat(user.tenantId()).isEqualTo("TSP1");
        assertThat(user.roles()).containsExactly("SP_ADMIN");
        assertThat(user.permissions()).contains("sp.home.read", "sp.announcement.read");
        // AuthGuardFilter 每请求回填的实时权限与登录下发同口径（V45 模板授权后不再 403）。
        assertThat(service.permissionsOf("TSP1", "USP1"))
                .contains("sp.home.read", "sp.announcement.read");
    }

    @Test
    void disabled_user_and_suspended_tenant_are_rejected() {
        repository.userStatus = "DISABLED";
        assertThatThrownBy(() -> service.authenticate("PLATFORM", "admin", "ChangeMe123!", Entry.MGMT))
                .extracting(e -> ((IdentityAuthException) e).failure())
                .isEqualTo(AuthFailure.DISABLED);

        repository.userStatus = "ACTIVE";
        repository.leaseStatus = "SUSPENDED";
        assertThatThrownBy(() -> service.authenticate("PLATFORM", "admin", "ChangeMe123!", Entry.MGMT))
                .extracting(e -> ((IdentityAuthException) e).failure())
                .isEqualTo(AuthFailure.TENANT_SUSPENDED);
    }

    @Test
    void mfaEnabledAccountRequiresValidTotpCode() {
        repository.mfaEnabled = true;
        repository.mfaSecret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
        // 未带动态码
        assertThatThrownBy(() -> service.authenticate("PLATFORM", "admin", "ChangeMe123!", Entry.MGMT))
                .extracting(e -> ((IdentityAuthException) e).failure())
                .isEqualTo(AuthFailure.MFA_REQUIRED);
        // 错误动态码
        assertThatThrownBy(() -> service.authenticate(
                "PLATFORM", "admin", "ChangeMe123!", Entry.MGMT, null, "000000"))
                .extracting(e -> ((IdentityAuthException) e).failure())
                .isEqualTo(AuthFailure.MFA_CODE_INVALID);
        // 正确动态码
        String code = TotpVerifier.codeAt(repository.mfaSecret,
                java.time.Instant.now().getEpochSecond());
        AuthUser user = service.authenticate(
                "PLATFORM", "admin", "ChangeMe123!", Entry.MGMT, null, code);
        assertThat(user.userNo()).isEqualTo("U0001");
    }

    @Test
    void platformMfaMandatoryWhenToggleEnabled() {
        org.springframework.test.util.ReflectionTestUtils.setField(
                service, "enforcePlatformMfa", true);
        assertThatThrownBy(() -> service.authenticate("PLATFORM", "admin", "ChangeMe123!", Entry.MGMT))
                .extracting(e -> ((IdentityAuthException) e).failure())
                .isEqualTo(AuthFailure.MFA_REQUIRED);
    }

    @Test
    void session_lifecycle_open_refresh_revoke() {        Instant now = Instant.now();
        service.openSession(new SessionCommand("s1", "0", "U0001", "MGMT",
                "hash1", now, now.plusSeconds(60), 1));
        assertThat(service.sessionActive("s1", "hash1", 1)).isTrue();
        service.refreshSession("s1", "hash2", now.plusSeconds(120));
        assertThat(repository.sessions.get("s1").hash).isEqualTo("hash2");
        // F15 G1：刷新轮换后旧令牌哈希立即失效，不能等 30 分钟自然过期。
        assertThat(service.sessionActive("s1", "hash1", 1)).isFalse();
        assertThat(service.sessionActive("s1", "hash2", 1)).isTrue();
        // 版本不一致同样失效。
        assertThat(service.sessionActive("s1", "hash2", 2)).isFalse();
        service.revokeSession("s1", "LOGOUT");
        assertThat(service.sessionActive("s1", "hash2", 1)).isFalse();
    }

    @Test
    void change_password_revokes_sessions_and_rejects_old_password() {
        Instant now = Instant.now();
        service.openSession(new SessionCommand("s1", "0", "U0001", "MGMT",
                "hash1", now, now.plusSeconds(60), 1));
        service.changePassword("U0001", "ChangeMe123!", "NewPass123!");
        assertThat(repository.passwordHash).startsWith("{bcrypt}");
        assertThat(service.sessionActive("s1", "hash1", 1)).isFalse();
        assertThatThrownBy(() -> service.changePassword("U0001", "WrongOld", "NewPass456!"))
                .isInstanceOf(IdentityAuthException.class);
    }

    @Test
    void me_and_token_version_read_from_repository() {
        assertThat(service.me("U0001").loginName()).isEqualTo("admin");
        assertThat(service.tokenVersion("U0001")).isEqualTo(1);
        assertThat(service.tenantActive("0")).isTrue();
    }

    static final class FakeRepository implements IdentityRepository {
        final List<String> logins = new ArrayList<>();
        final java.util.Map<String, Session> sessions = new java.util.HashMap<>();
        String userStatus = "ACTIVE";
        String leaseStatus = "ACTIVE";
        boolean mfaEnabled = false;
        String mfaSecret = null;

        @Override
        public java.util.Optional<String> findTenantIdByCode(String tenantCode) {
            return switch (tenantCode) {
                case "PLATFORM" -> java.util.Optional.of("0");
                case "DEMO" -> java.util.Optional.of("T0002");
                case "SPDEMO" -> java.util.Optional.of("TSP1");
                default -> java.util.Optional.empty();
            };
        }

        @Override
        public List<UserRecord> findUsers(String tenantId, String loginName) {
            if ("spadmin".equals(loginName)) {
                String tenant = tenantId == null ? "TSP1" : tenantId;
                return List.of(new UserRecord("USP1", tenant, "SP", tenant, "spadmin",
                        "{noop}SpPass123!", userStatus, 1, false));
            }
            if (!"admin".equals(loginName)) return List.of();
            String tenant = tenantId == null ? "0" : tenantId;
            return List.of(new UserRecord("U0001", tenant, "PLATFORM", "0", "admin",
                    "{noop}ChangeMe123!", userStatus, 1, false, mfaEnabled, mfaSecret));
        }

        @Override
        public Optional<LeaseRecord> findLease(String tenantId) {
            return Optional.of(new LeaseRecord(leaseStatus, null));
        }

        @Override
        public List<String> findRoles(String tenantId, String userNo) {
            return "USP1".equals(userNo) ? List.of("SP_ADMIN") : List.of("ADMIN");
        }

        @Override
        public List<String> findPermissions(String tenantId, String userNo) {
            return "USP1".equals(userNo)
                    ? List.of("sp.home.read", "sp.announcement.read")
                    : List.of("trade.order.read");
        }

        @Override
        public Optional<MeRecord> findMe(String userNo) {
            return Optional.of(new MeRecord("U0001", "admin", "0", "PLATFORM"));
        }

        @Override
        public Optional<Integer> findTokenVersion(String userNo) {
            return Optional.of(1);
        }

        String passwordHash = "{noop}ChangeMe123!";

        final java.util.List<SmsRecord> sms = new java.util.ArrayList<>();
        String mobileHash = SmsAuthServiceImpl.sha256("13800000000");

        @Override
        public java.util.Optional<UserRecord> findUserByMobileHash(String tenantId, String mobileHash) {
            if (!this.mobileHash.equals(mobileHash)) return java.util.Optional.empty();
            return java.util.Optional.of(new UserRecord("U0001", tenantId, "MCH", tenantId, "admin",
                    passwordHash, userStatus, 1, false));
        }

        @Override
        public java.util.Optional<SmsRecord> findLatestSms(String tenantId, String mobileHash, String scene) {
            return sms.isEmpty() ? java.util.Optional.empty()
                    : java.util.Optional.of(sms.get(sms.size() - 1));
        }

        @Override
        public int countSmsToday(String tenantId, String mobileHash, String scene) {
            return sms.size();
        }

        @Override
        public void insertSms(String tenantId, String mobileHash, String mobileMask, String scene,
                              String codeHash, int sendCount, Instant expireAt, String requestIp) {
            sms.add(new SmsRecord(sms.size() + 1L, codeHash, 0, expireAt, null, Instant.now()));
        }

        @Override
        public void incrementSmsFail(long id) {
            for (int i = 0; i < sms.size(); i++) {
                SmsRecord r = sms.get(i);
                if (r.id() == id) {
                    sms.set(i, new SmsRecord(r.id(), r.codeHash(), r.failCount() + 1,
                            r.expireAt(), r.usedAt(), r.createdAt()));
                }
            }
        }

        @Override
        public void markSmsUsed(long id) {
            for (int i = 0; i < sms.size(); i++) {
                SmsRecord r = sms.get(i);
                if (r.id() == id) {
                    sms.set(i, new SmsRecord(r.id(), r.codeHash(), r.failCount(),
                            r.expireAt(), Instant.now(), r.createdAt()));
                }
            }
        }

        @Override
        public java.util.Optional<String> findPasswordHash(String userNo) {
            return java.util.Optional.of(passwordHash);
        }

        @Override
        public void changePassword(String userNo, String passwordHash) {
            this.passwordHash = passwordHash;
        }

        @Override
        public void revokeUserSessions(String userNo) {
            sessions.values().forEach(s -> s.revoked = true);
        }

        @Override
        public void openSession(SessionCommand command) {
            sessions.put(command.sessionId(),
                    new Session(command.tokenHash(), command.tokenVersion(), false));
        }

        @Override
        public boolean sessionActive(String sessionId, String tokenHash, int tokenVersion) {
            Session session = sessions.get(sessionId);
            return session != null && !session.revoked && session.version == tokenVersion
                    && session.hash.equals(tokenHash);
        }

        @Override
        public void revokeSession(String sessionId, String reason) {
            Session session = sessions.get(sessionId);
            if (session != null) session.revoked = true;
        }

        @Override
        public void refreshSession(String sessionId, String tokenHash, Instant expireAt) {
            Session session = sessions.get(sessionId);
            if (session != null) session.hash = tokenHash;
        }

        @Override
        public void recordLogin(String userNo, String tenantId, String entry, String loginType,
                                boolean success, String failReason, String ip, String userAgent) {
            // F12 P2：ip 一并记录，供"密码登录 login_log 落 IP"断言。
            logins.add((success ? "SUCCESS" : "FAIL") + ":" + entry + ":ip=" + ip);
        }

        static final class Session {
            String hash;
            final int version;
            boolean revoked;

            Session(String hash, int version, boolean revoked) {
                this.hash = hash;
                this.version = version;
                this.revoked = revoked;
            }
        }
    }
}
