package com.pay.milipay.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.contracts.identity.AuthFailure;
import com.pay.milipay.contracts.identity.AuthUser;
import com.pay.milipay.contracts.identity.Entry;
import com.pay.milipay.contracts.identity.IdentityAuthException;
import com.pay.milipay.contracts.identity.SessionCommand;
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
    private IdentityAuthService service;

    @BeforeEach
    void setUp() {
        repository = new FakeRepository();
        PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        service = new IdentityAuthService(repository, encoder);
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
    void same_login_name_is_isolated_by_tenant_code() {
        assertThat(service.authenticate("PLATFORM", "admin", "ChangeMe123!", Entry.MGMT).tenantId())
                .isEqualTo("0");
        assertThat(service.authenticate("DEMO", "admin", "ChangeMe123!", Entry.MGMT).tenantId())
                .isEqualTo("T0002");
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
    void session_lifecycle_open_refresh_revoke() {
        Instant now = Instant.now();
        service.openSession(new SessionCommand("s1", "0", "U0001", "MGMT",
                "hash1", now, now.plusSeconds(60), 1));
        assertThat(service.sessionActive("s1")).isTrue();
        service.refreshSession("s1", "hash2", now.plusSeconds(120));
        assertThat(repository.sessions.get("s1").hash).isEqualTo("hash2");
        service.revokeSession("s1", "LOGOUT");
        assertThat(service.sessionActive("s1")).isFalse();
    }

    @Test
    void change_password_revokes_sessions_and_rejects_old_password() {
        Instant now = Instant.now();
        service.openSession(new SessionCommand("s1", "0", "U0001", "MGMT",
                "hash1", now, now.plusSeconds(60), 1));
        service.changePassword("U0001", "ChangeMe123!", "NewPass123!");
        assertThat(repository.passwordHash).startsWith("{bcrypt}");
        assertThat(service.sessionActive("s1")).isFalse();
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

        @Override
        public java.util.Optional<String> findTenantIdByCode(String tenantCode) {
            return switch (tenantCode) {
                case "PLATFORM" -> java.util.Optional.of("0");
                case "DEMO" -> java.util.Optional.of("T0002");
                default -> java.util.Optional.empty();
            };
        }

        @Override
        public List<UserRecord> findUsers(String tenantId, String loginName) {
            if (!"admin".equals(loginName)) return List.of();
            String tenant = tenantId == null ? "0" : tenantId;
            return List.of(new UserRecord("U0001", tenant, "PLATFORM", "admin",
                    "{noop}ChangeMe123!", userStatus, 1, false));
        }

        @Override
        public Optional<LeaseRecord> findLease(String tenantId) {
            return Optional.of(new LeaseRecord(leaseStatus, null));
        }

        @Override
        public List<String> findRoles(String tenantId, String userNo) {
            return List.of("ADMIN");
        }

        @Override
        public List<String> findPermissions(String tenantId, String userNo) {
            return List.of("trade.order.read");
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
        String mobileHash = SmsAuthService.sha256("13800000000");

        @Override
        public java.util.Optional<UserRecord> findUserByMobileHash(String tenantId, String mobileHash) {
            if (!this.mobileHash.equals(mobileHash)) return java.util.Optional.empty();
            return java.util.Optional.of(new UserRecord("U0001", tenantId, "MCH", "admin",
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
            sessions.put(command.sessionId(), new Session(command.tokenHash(), false));
        }

        @Override
        public boolean sessionActive(String sessionId) {
            Session session = sessions.get(sessionId);
            return session != null && !session.revoked;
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
            logins.add((success ? "SUCCESS" : "FAIL") + ":" + entry);
        }

        static final class Session {
            String hash;
            boolean revoked;

            Session(String hash, boolean revoked) {
                this.hash = hash;
                this.revoked = revoked;
            }
        }
    }
}
