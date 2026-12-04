package com.pay.milipay.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.kernel.money.Rounding;
import org.junit.jupiter.api.Test;

class RoundingTest {

    @Test
    void half_up_rounds_at_five() {
        assertThat(Rounding.HALF_UP.apply(15, 10)).isEqualTo(2);
        assertThat(Rounding.HALF_UP.apply(14, 10)).isEqualTo(1);
    }

    @Test
    void down_truncates() {
        assertThat(Rounding.DOWN.apply(19, 10)).isEqualTo(1);
    }

    @Test
    void half_even_avoids_bias() {
        assertThat(Rounding.HALF_EVEN.apply(15, 10)).isEqualTo(2);
        assertThat(Rounding.HALF_EVEN.apply(25, 10)).isEqualTo(2);
        assertThat(Rounding.HALF_EVEN.apply(35, 10)).isEqualTo(4);
    }
}
