package com.pay.milipay.identity.service;

import com.pay.milipay.identity.*;
import com.pay.milipay.identity.service.*;
import com.pay.milipay.identity.repository.*;

import com.pay.milipay.identity.service.SmsAuthService;

import com.pay.milipay.identity.service.impl.SmsAuthServiceImpl;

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
    private com.pay.milipay.identity.service.LoginAttemptService attemptService;
    private SmsAuthService service;

    @BeforeEach
    void setUp() {
        repository = new IdentityAuthServiceTest.FakeRepository();
        attemptService = org.mockito.Mockito.mock(
                com.pay.milipay.identity.service.LoginAttemptService.class);
        service = new SmsAuthServiceImpl(repository, attemptService, true);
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

    @Test
    void smsFailureCountsByLoginNameNotUserNo() {
        // F12 P1-6：短信与密码路径统一按 loginName 计数（FakeRepository：U0001 的 loginName=admin），
        // 锁定状态跨入口生效（第 594 行：锁定期间不得短信绕过）。
        service.send("PLATFORM", "13800000000", Entry.MCH, null);
        assertThatThrownBy(() -> service.login("PLATFORM", "13800000000", "000000", Entry.MCH, null))
                .isInstanceOf(IdentityAuthException.class);

        org.mockito.Mockito.verify(attemptService).recordFailure(
                org.mockito.ArgumentMatchers.eq("0"),
                org.mockito.ArgumentMatchers.eq("admin"),
                org.mockito.ArgumentMatchers.isNull(),
                org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.verify(attemptService, org.mockito.Mockito.never())
                .recordFailure(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq("U0001"),
                        org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void smsSuccessClearsCounterByLoginName() {
        // F12 P1-6：成功清零与失败计数同键（原实现按 userNo 清，清不到 mobile/loginName 键的计数行）。
        String code = service.send("PLATFORM", "13800000000", Entry.MCH, null).devCode().orElseThrow();
        service.login("PLATFORM", "13800000000", code, Entry.MCH, null);

        org.mockito.Mockito.verify(attemptService).recordSuccess(
                org.mockito.ArgumentMatchers.eq("admin"),
                org.mockito.ArgumentMatchers.isNull());
    }
}
