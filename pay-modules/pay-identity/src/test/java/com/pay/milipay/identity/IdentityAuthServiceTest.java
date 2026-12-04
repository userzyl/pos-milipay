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
        AuthUser user = service.authenticate("admin", "ChangeMe123!", Entry.MGMT);
        assertThat(user.userNo()).isEqualTo("U0001");
        assertThat(user.roles()).containsExactly("ADMIN");
        assertThat(user.permissions()).contains("trade.order.read");
        assertThat(repository.logins).hasSize(1);
        assertThat(repository.logins.get(0)).contains("SUCCESS");
    }

    @Test
    void wrong_password_is_rejected_without_enumeration() {
        assertThatThrownBy(() -> service.authenticate("admin", "bad", Entry.MGMT))
                .isInstanceOf(IdentityAuthException.class)
                .extracting(e -> ((IdentityAuthException) e).failure())
                .isEqualTo(AuthFailure.BAD_CREDENTIALS);
        assertThatThrownBy(() -> service.authenticate("nobody", "x", Entry.MGMT))
                .isInstanceOf(IdentityAuthException.class);
    }

    @Test
    void disabled_user_and_suspended_tenant_are_rejected() {
        repository.userStatus = "DISABLED";
        assertThatThrownBy(() -> service.authenticate("admin", "ChangeMe123!", Entry.MGMT))
                .extracting(e -> ((IdentityAuthException) e).failure())
                .isEqualTo(AuthFailure.DISABLED);

        repository.userStatus = "ACTIVE";
        repository.leaseStatus = "SUSPENDED";
        assertThatThrownBy(() -> service.authenticate("admin", "ChangeMe123!", Entry.MGMT))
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
    void me_and_token_version_read_from_repository() {
        assertThat(service.me("U0001").loginName()).isEqualTo("admin");
        assertThat(service.tokenVersion("U0001")).isEqualTo(1);
        assertThat(service.tenantActive("0")).isTrue();
    }

    private static final class FakeRepository implements IdentityRepository {
        final List<String> logins = new ArrayList<>();
        final java.util.Map<String, Session> sessions = new java.util.HashMap<>();
        String userStatus = "ACTIVE";
        String leaseStatus = "ACTIVE";

        @Override
        public List<UserRecord> findUsers(String loginName) {
            if (!"admin".equals(loginName)) return List.of();
            return List.of(new UserRecord("U0001", "0", "PLATFORM", "admin",
                    "{noop}ChangeMe123!", userStatus, 1));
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
