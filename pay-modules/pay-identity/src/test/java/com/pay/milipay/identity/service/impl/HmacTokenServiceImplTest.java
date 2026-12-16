package com.pay.milipay.identity.service.impl;


import static org.assertj.core.api.Assertions.assertThat;
import com.pay.milipay.identity.service.InMemoryTokenState;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.isolation.context.DataScope;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.isolation.security.TokenResult;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HmacTokenServiceImplTest {

    private InMemoryTokenState state;
    private HmacTokenServiceImpl service;

    @BeforeEach
    void setUp() {
        state = new InMemoryTokenState();
        service = new HmacTokenServiceImpl(new ObjectMapper(), state, state, "test-secret");
    }

    @Test
    void blank_profile_with_default_secret_fails_fast() {
        HmacTokenServiceImpl blank = new HmacTokenServiceImpl(new ObjectMapper(), state, state,
                "local-dev-only-change-me");
        org.springframework.test.util.ReflectionTestUtils.setField(blank, "activeProfiles", "");

        org.assertj.core.api.Assertions.assertThatThrownBy(blank::validateSecret)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("token-secret");
    }

    @Test
    void explicit_local_profile_may_use_default_secret() {
        HmacTokenServiceImpl local = new HmacTokenServiceImpl(new ObjectMapper(), state, state,
                "local-dev-only-change-me");
        org.springframework.test.util.ReflectionTestUtils.setField(local, "activeProfiles", "local");

        local.validateSecret();
    }

    private TokenClaims claims(long expiresAt, List<String> roles, DataScope scope, int version) {
        long now = Instant.now().getEpochSecond();
        return new TokenClaims("u1", "M0001", "SP0001", roles, List.of("trade.order.read"),
                scope, "MCH", "INDIRECT", now, expiresAt, version, "s1", false, false);
    }

    @Test
    void valid_token_passes_all_six_steps() {
        String token = service.issue(claims(Instant.now().plusSeconds(600).getEpochSecond(),
                List.of("ADMIN"), DataScope.MERCHANT, 0));
        TokenResult result = service.validate(token);
        assertThat(result.valid()).isTrue();
        assertThat(result.claims().tenantId()).isEqualTo("M0001");
    }

    @Test
    void tampered_signature_is_rejected() {
        String token = service.issue(claims(Instant.now().plusSeconds(600).getEpochSecond(),
                List.of("ADMIN"), DataScope.MERCHANT, 0));
        String[] parts = token.split("\\.");
        char first = parts[2].charAt(0);
        parts[2] = (first == 'A' ? 'B' : 'A') + parts[2].substring(1);
        assertThat(service.validate(String.join(".", parts)).errorCode()).isEqualTo(CommonErrorCode.AUTH_INVALID);
    }

    @Test
    void expired_token_is_rejected() {
        String token = service.issue(claims(Instant.now().minusSeconds(1).getEpochSecond(),
                List.of("ADMIN"), DataScope.MERCHANT, 0));
        assertThat(service.validate(token).valid()).isFalse();
    }

    @Test
    void version_bump_invalidates_old_token() {
        String token = service.issue(claims(Instant.now().plusSeconds(600).getEpochSecond(),
                List.of("ADMIN"), DataScope.MERCHANT, 0));
        state.bumpVersion("u1");
        assertThat(service.validate(token).errorCode()).isEqualTo(CommonErrorCode.AUTH_INVALID);
    }

    @Test
    void suspended_tenant_is_rejected() {
        String token = service.issue(claims(Instant.now().plusSeconds(600).getEpochSecond(),
                List.of("ADMIN"), DataScope.MERCHANT, 0));
        state.setLease("M0001", false);
        assertThat(service.validate(token).errorCode()).isEqualTo(CommonErrorCode.TENANT_SUSPENDED);
    }

    @Test
    void missing_role_or_scope_is_rejected() {
        String noRole = service.issue(claims(Instant.now().plusSeconds(600).getEpochSecond(),
                List.of(), DataScope.MERCHANT, 0));
        assertThat(service.validate(noRole).errorCode()).isEqualTo(CommonErrorCode.AUTH_DECLARATION_MISSING);
        String noScope = service.issue(claims(Instant.now().plusSeconds(600).getEpochSecond(),
                List.of("ADMIN"), null, 0));
        assertThat(service.validate(noScope).errorCode()).isEqualTo(CommonErrorCode.AUTH_DECLARATION_MISSING);
    }
}
