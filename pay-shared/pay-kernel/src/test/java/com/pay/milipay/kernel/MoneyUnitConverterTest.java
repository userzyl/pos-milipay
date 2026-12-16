package com.pay.milipay.kernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.kernel.money.MoneyUnitConverter;
import org.junit.jupiter.api.Test;

/** §4.11.3 / §4.11.6：金额只在适配器层经此转换，不得出现 double 换算。 */
class MoneyUnitConverterTest {

    @Test
    void fenToYuan_keepsTwoDecimals() {
        assertThat(MoneyUnitConverter.fenToYuan(0)).isEqualTo("0.00");
        assertThat(MoneyUnitConverter.fenToYuan(1)).isEqualTo("0.01");
        assertThat(MoneyUnitConverter.fenToYuan(10)).isEqualTo("0.10");
        assertThat(MoneyUnitConverter.fenToYuan(1234)).isEqualTo("12.34");
        assertThat(MoneyUnitConverter.fenToYuan(100_000)).isEqualTo("1000.00");
    }

    @Test
    void fenToYuan_exactAtLargeAmount() {
        // double 路径在 9999999999 分（99,999,999.99 元）已丢精度，BigDecimal 路径必须精确。
        assertThat(MoneyUnitConverter.fenToYuan(9_999_999_999L)).isEqualTo("99999999.99");
        assertThat(MoneyUnitConverter.fenToYuan(Long.MAX_VALUE))
                .isEqualTo(String.format("%d.%02d", Long.MAX_VALUE / 100, Long.MAX_VALUE % 100));
    }

    @Test
    void fenToYuan_negativeKeepsSign() {
        assertThat(MoneyUnitConverter.fenToYuan(-1)).isEqualTo("-0.01");
        assertThat(MoneyUnitConverter.fenToYuan(-1234)).isEqualTo("-12.34");
    }

    @Test
    void yuanToFenExact_roundTrips() {
        assertThat(MoneyUnitConverter.yuanToFenExact("0.01")).isEqualTo(1);
        assertThat(MoneyUnitConverter.yuanToFenExact("12.34")).isEqualTo(1234);
        assertThat(MoneyUnitConverter.yuanToFenExact("12.3")).isEqualTo(1230);
        assertThat(MoneyUnitConverter.yuanToFenExact("12")).isEqualTo(1200);
        assertThat(MoneyUnitConverter.yuanToFenExact("-12.34")).isEqualTo(-1234);
        assertThat(MoneyUnitConverter.yuanToFenExact("99999999.99")).isEqualTo(9_999_999_999L);
    }

    @Test
    void yuanToFenExact_rejectsThirdDecimal() {
        assertThatThrownBy(() -> MoneyUnitConverter.yuanToFenExact("0.001"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("精度");
        assertThat(MoneyUnitConverter.isUnparsable("0.001")).isTrue();
    }

    @Test
    void yuanToFenExact_rejectsBlankAndGarbage() {
        assertThatThrownBy(() -> MoneyUnitConverter.yuanToFenExact(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MoneyUnitConverter.yuanToFenExact("  "))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MoneyUnitConverter.yuanToFenExact("12.3.4"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(MoneyUnitConverter.isUnparsable("abc")).isTrue();
        assertThat(MoneyUnitConverter.isUnparsable("12.34")).isFalse();
    }

    @Test
    void yuanToFen_multipliesExactly() {
        assertThat(MoneyUnitConverter.yuanToFen(12)).isEqualTo(1200);
        assertThatThrownBy(() -> MoneyUnitConverter.yuanToFen(Long.MAX_VALUE))
                .isInstanceOf(ArithmeticException.class);
    }
}
