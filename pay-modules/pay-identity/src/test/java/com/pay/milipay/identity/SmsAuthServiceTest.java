package com.pay.milipay.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.contracts.identity.AuthUser;
import com.pay.milipay.contracts.identity.Entry;
import com.pay.milipay.contracts.identity.IdentityAuthException;
import com.pay.milipay.contracts.identity.SmsThrottledException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SmsAuthServiceTest {

    private IdentityAuthServiceTest.FakeRepository repository;
    private SmsAuthService service;

    @BeforeEach
    void setUp() {
        repository = new IdentityAuthServiceTest.FakeRepository();
        service = new SmsAuthService(repository, true);
    }

    @Test
    void send_then_login_with_dev_code() {
        SmsAuthService.SendResult sent = service.send("PLATFORM", "13800000000", Entry.MCH, "127.0.0.1");
        assertThat(sent.maskedMobile()).isEqualTo("138****0000");
        String code = sent.devCode().orElseThrow();
        AuthUser user = service.login("PLATFORM", "13800000000", code, Entry.MCH);
        assertThat(user.userNo()).isEqualTo("U0001");
        assertThat(user.tenantId()).isEqualTo("0");
    }

    @Test
    void second_send_within_60s_is_throttled() {
        service.send("PLATFORM", "13800000000", Entry.MCH, null);
        assertThatThrownBy(() -> service.send("PLATFORM", "13800000000", Entry.MCH, null))
                .isInstanceOf(SmsThrottledException.class);
    }

    @Test
    void wrong_code_five_times_voids_the_code() {
        String code = service.send("PLATFORM", "13800000000", Entry.MCH, null).devCode().orElseThrow();
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> service.login("PLATFORM", "13800000000", "000000", Entry.MCH))
                    .isInstanceOf(IdentityAuthException.class);
        }
        assertThatThrownBy(() -> service.login("PLATFORM", "13800000000", code, Entry.MCH))
                .isInstanceOf(IdentityAuthException.class);
    }

    @Test
    void platform_entry_cannot_use_sms() {
        assertThatThrownBy(() -> service.send("PLATFORM", "13800000000", Entry.MGMT, null))
                .isInstanceOf(IdentityAuthException.class);
    }

    @Test
    void unknown_mobile_does_not_leak_existence() {
        SmsAuthService.SendResult sent = service.send("PLATFORM", "13900000000", Entry.MCH, null);
        assertThat(sent.devCode()).isEmpty();
        assertThatThrownBy(() -> service.login("PLATFORM", "13900000000", "123456", Entry.MCH))
                .isInstanceOf(IdentityAuthException.class);
    }
}
