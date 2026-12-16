package com.pay.milipay.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** §3.11.5 B-15：密码 ≥10 位 + 三类字符 + 不与最近 3 次同 + 90 天（仅平台岗）。 */
class PasswordPolicyTest {

    @Test
    void acceptsStrongPassword() {
        PasswordPolicy.assertStrength("Abcdef1!xy");   // 10 位，四类
        PasswordPolicy.assertStrength("abcdefg1!x");   // 10 位，三类（小写+数字+符号）
    }

    @Test
    void rejectsTooShort() {
        // 9 位四类也不行：长度是硬下限
        assertThatThrownBy(() -> PasswordPolicy.assertStrength("Abcdef1!x"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不得少于 10 位");
    }

    @Test
    void rejectsTooFewClasses() {
        // 12 位但只有两类（小写 + 数字）
        assertThatThrownBy(() -> PasswordPolicy.assertStrength("abcdefghij12"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("至少三类");
    }

    @Test
    void rejectsEmpty() {
        assertThatThrownBy(() -> PasswordPolicy.assertStrength(null))
                .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> PasswordPolicy.assertStrength(""))
                .isInstanceOf(BizException.class);
    }

    @Test
    void classCountCountsFourClasses() {
        assertThat(PasswordPolicy.classCount("Aa1!")).isEqualTo(4);
        assertThat(PasswordPolicy.classCount("aa1!")).isEqualTo(3);
        assertThat(PasswordPolicy.classCount("aaaa")).isEqualTo(1);
        assertThat(PasswordPolicy.classCount("")).isZero();
    }

    @Test
    void rejectsPasswordInHistory() {
        // 命中最近 3 次 → 拒绝
        assertThatThrownBy(() -> PasswordPolicy.assertNotInHistory(true))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("最近 3 次");
    }

    @Test
    void allowsPasswordNotInHistory() {
        PasswordPolicy.assertNotInHistory(false);
    }

    @Test
    void trimsHistoryToDepth() {
        List<String> trimmed = PasswordPolicy.trimHistory(List.of("h1", "h2", "h3", "h4", "h5"));

        assertThat(trimmed).containsExactly("h1", "h2", "h3");
    }

    @Test
    void trimsShortHistoryUntouched() {
        assertThat(PasswordPolicy.trimHistory(List.of("h1", "h2"))).containsExactly("h1", "h2");
        assertThat(PasswordPolicy.trimHistory(null)).isEmpty();
    }

    @Test
    void platformPasswordExpiresAfter90Days() {
        LocalDateTime changed = LocalDateTime.now().minusDays(91);

        assertThat(PasswordPolicy.expired(changed, true)).isTrue();
    }

    @Test
    void platformPasswordValidWithin90Days() {
        LocalDateTime changed = LocalDateTime.now().minusDays(30);

        assertThat(PasswordPolicy.expired(changed, true)).isFalse();
    }

    @Test
    void nonPlatformPasswordNeverExpires() {
        // 第 629 行"90 天强制更换（平台岗）"——非平台岗不适用
        LocalDateTime changed = LocalDateTime.now().minusDays(1000);

        assertThat(PasswordPolicy.expired(changed, false)).isFalse();
        assertThat(PasswordPolicy.daysUntilExpiry(changed, false)).isNull();
    }

    @Test
    void nullChangedAtMeansMustChangeForPlatform() {
        assertThat(PasswordPolicy.expired(null, true)).isTrue();
        assertThat(PasswordPolicy.expired(null, false)).isFalse();
    }

    @Test
    void daysUntilExpiryCountsDown() {
        LocalDateTime changed = LocalDateTime.now().minusDays(80);

        Long days = PasswordPolicy.daysUntilExpiry(changed, true);

        assertThat(days).isNotNull();
        assertThat(days).isBetween(8L, 10L);
    }
}
