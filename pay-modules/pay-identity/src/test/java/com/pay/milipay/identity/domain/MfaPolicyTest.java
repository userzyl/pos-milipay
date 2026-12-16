package com.pay.milipay.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import org.junit.jupiter.api.Test;

/** §3.11.5 B-15：平台岗强制 TOTP；服务商/商户管理员可开启；开 MFA 后找回仍需 MFA。 */
class MfaPolicyTest {

    @Test
    void platformDomainIsMandatory() {
        assertThat(MfaPolicy.mandatory(MfaPolicy.Domain.PLATFORM)).isTrue();
        assertThat(MfaPolicy.mandatory(MfaPolicy.Domain.SERVICE_PROVIDER)).isFalse();
        assertThat(MfaPolicy.mandatory(MfaPolicy.Domain.MERCHANT)).isFalse();
        assertThat(MfaPolicy.mandatory(MfaPolicy.Domain.DIRECT_MERCHANT)).isFalse();
    }

    @Test
    void nonPlatformDomainsAreOptional() {
        assertThat(MfaPolicy.optional(MfaPolicy.Domain.SERVICE_PROVIDER)).isTrue();
        assertThat(MfaPolicy.optional(MfaPolicy.Domain.MERCHANT)).isTrue();
        // 平台岗是强制，不叫"可选"
        assertThat(MfaPolicy.optional(MfaPolicy.Domain.PLATFORM)).isFalse();
    }

    @Test
    void platformWithoutSecretCannotLogin() {
        assertThatThrownBy(() -> MfaPolicy.assertLoginAllowed(MfaPolicy.Domain.PLATFORM, false, false))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("必须绑定并开启 TOTP");
    }

    @Test
    void platformWithSecretCanLogin() {
        MfaPolicy.assertLoginAllowed(MfaPolicy.Domain.PLATFORM, true, true);
    }

    @Test
    void platformWithSecretButDisabledCannotLogin() {
        // 已绑定但本人把开关关了：平台岗不允许这种状态通过
        assertThatThrownBy(() -> MfaPolicy.assertLoginAllowed(MfaPolicy.Domain.PLATFORM, false, true))
                .isInstanceOf(BizException.class);
    }

    @Test
    void merchantAdminWithoutMfaCanLogin() {
        // 可开启 ≠ 强制
        MfaPolicy.assertLoginAllowed(MfaPolicy.Domain.MERCHANT, false, false);
    }

    @Test
    void codeMustBeSixDigits() {
        assertThatThrownBy(() -> MfaPolicy.assertCodeAccepted("12345", true))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("6 位数字");
        assertThatThrownBy(() -> MfaPolicy.assertCodeAccepted("abcdef", true))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> MfaPolicy.assertCodeAccepted(null, true))
                .isInstanceOf(BizException.class);
    }

    @Test
    void validCodeFormatButWrongValueRejected() {
        assertThatThrownBy(() -> MfaPolicy.assertCodeAccepted("123456", false))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("动态码错误");
    }

    @Test
    void validCodeAccepted() {
        MfaPolicy.assertCodeAccepted("123456", true);
    }

    @Test
    void recoveryRequiresMfaWhenEnabled() {
        // 第 631 行"开启后找回密码仍需 MFA"
        assertThatThrownBy(() -> MfaPolicy.assertRecoveryAllowed(true, false))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("仍需通过 MFA");
    }

    @Test
    void recoveryWithoutMfaEnabledPasses() {
        MfaPolicy.assertRecoveryAllowed(false, false);
    }

    @Test
    void recoveryWithMfaPassedPasses() {
        MfaPolicy.assertRecoveryAllowed(true, true);
    }
}
