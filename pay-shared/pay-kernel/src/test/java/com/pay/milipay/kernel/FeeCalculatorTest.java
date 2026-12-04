package com.pay.milipay.kernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.kernel.money.FeeCalculator;
import com.pay.milipay.kernel.money.FeeCalculator.FeeRequest;
import com.pay.milipay.kernel.money.FeeCalculator.FeeResult;
import com.pay.milipay.kernel.money.RatePlan;
import com.pay.milipay.kernel.money.Rounding;
import org.junit.jupiter.api.Test;

class FeeCalculatorTest {

    @Test
    void default_rate_chain_matches_numeric_baseline() {
        FeeResult result = FeeCalculator.calculate(
                new FeeRequest(10_000L, 38, null, null, Rounding.HALF_UP));
        assertThat(result.feeFen()).isEqualTo(38L);
        assertThat(result.netFen()).isEqualTo(9_962L);
    }

    @Test
    void zero_rate_is_free() {
        assertThat(FeeCalculator.calculate(new FeeRequest(1L, 0, null, null, Rounding.HALF_UP)).feeFen())
                .isZero();
    }

    @Test
    void one_basis_point_rounds_half_up() {
        assertThat(FeeCalculator.calculate(new FeeRequest(1L, 1, null, null, Rounding.HALF_UP)).feeFen())
                .isZero();
        assertThat(FeeCalculator.calculate(new FeeRequest(5_000L, 1, null, null, Rounding.HALF_UP)).feeFen())
                .isEqualTo(1L);
    }

    @Test
    void cap_and_floor_are_applied_after_rounding() {
        FeeResult capped = FeeCalculator.calculate(
                new FeeRequest(1_000_000L, 38, null, 100L, Rounding.HALF_UP));
        assertThat(capped.feeFen()).isEqualTo(100L);
        assertThat(capped.hitCap()).isTrue();

        FeeResult floored = FeeCalculator.calculate(
                new FeeRequest(100L, 38, 5L, null, Rounding.HALF_UP));
        assertThat(floored.feeFen()).isEqualTo(5L);
        assertThat(floored.hitFloor()).isTrue();
    }

    @Test
    void invalid_inputs_are_rejected() {
        assertThatThrownBy(() -> new FeeRequest(0L, 38, null, null, Rounding.HALF_UP))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FeeRequest(100L, 10_001, null, null, Rounding.HALF_UP))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FeeRequest(100L, 38, 10L, 5L, Rounding.HALF_UP))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> FeeCalculator.calculate(
                new FeeRequest(10L, 10_000, null, null, Rounding.HALF_UP)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rate_plan_identity_is_enforced() {
        RatePlan plan = RatePlan.of(38, 20, 15);
        assertThat(plan.platformBp()).isEqualTo(3);
        assertThat(plan.balanced()).isTrue();
        assertThatThrownBy(() -> RatePlan.of(38, 20, 20))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
