package com.pay.milipay.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.money.Money;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

    @ParameterizedTest
    @CsvSource({
            "0,0",
            "1,100",
            "0.01,1",
            "0.1,10",
            "100,10000",
            "99.62,9962",
            "123.45,12345",
            "-1.23,-123"
    })
    void parse_yuan_to_fen(String yuan, long expected) {
        assertThat(Money.parseYuan(yuan).fen()).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "1.234", ".5", "1.", "abc", "1e3", "1,000", "--1"})
    void reject_invalid_amount(String yuan) {
        assertThatThrownBy(() -> Money.parseYuan(yuan)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void arithmetic_is_exact_and_overflow_checked() {
        Money a = Money.parseYuan("0.10");
        Money b = Money.parseYuan("0.20");
        assertThat(a.add(b).fen()).isEqualTo(30);
        assertThat(b.subtract(a).fen()).isEqualTo(10);
        assertThatThrownBy(() -> Money.ofFen(Long.MAX_VALUE).add(Money.ofFen(1)))
                .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void format_never_uses_floating_point() {
        assertThat(Money.ofFen(9962).formatYuan()).isEqualTo("99.62");
        assertThat(Money.ofFen(5).formatYuan()).isEqualTo("0.05");
        assertThat(Money.ofFen(-5).formatYuan()).isEqualTo("-0.05");
        assertThat(Money.ofFen(0).formatYuan()).isEqualTo("0.00");
    }

    @Test
    void only_cny_is_supported() {
        assertThatThrownBy(() -> new Money(1, "USD")).isInstanceOf(IllegalArgumentException.class);
    }
}
