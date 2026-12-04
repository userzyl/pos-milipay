package com.pay.milipay.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.kernel.money.LimitResolver;
import com.pay.milipay.kernel.money.LimitResolver.LimitLayer;
import com.pay.milipay.kernel.money.LimitResolver.LimitResolution;
import org.junit.jupiter.api.Test;

class LimitResolverTest {

    @Test
    void strictest_layer_wins_and_source_is_returned() {
        LimitResolution result = LimitResolver.resolve(
                new LimitLayer("REGULATORY", 500_000L),
                new LimitLayer("CHANNEL", 300_000L),
                new LimitLayer("PLATFORM", 200_000L),
                new LimitLayer("MERCHANT", 100_000L));
        assertThat(result.effectiveFen()).isEqualTo(100_000L);
        assertThat(result.effectiveLayer()).isEqualTo("MERCHANT");
        assertThat(result.configured()).isTrue();
    }

    @Test
    void zero_or_null_means_unconfigured_not_zero_limit() {
        LimitResolution result = LimitResolver.resolve(
                new LimitLayer("REGULATORY", 0L),
                new LimitLayer("CHANNEL", null),
                new LimitLayer("PLATFORM", 200_000L),
                new LimitLayer("MERCHANT", 0L));
        assertThat(result.effectiveFen()).isEqualTo(200_000L);
        assertThat(result.effectiveLayer()).isEqualTo("PLATFORM");
    }

    @Test
    void no_layer_configured_must_be_rejected_by_caller() {
        LimitResolution result = LimitResolver.resolve(null, null, null, null);
        assertThat(result.configured()).isFalse();
        assertThat(result.effectiveFen()).isNull();
    }

    @Test
    void merchant_limit_above_platform_is_flagged_and_clamped() {
        LimitResolution result = LimitResolver.resolve(
                null, null,
                new LimitLayer("PLATFORM", 100_000L),
                new LimitLayer("MERCHANT", 300_000L));
        assertThat(result.effectiveFen()).isEqualTo(100_000L);
        assertThat(result.merchantExceedsPlatform()).isTrue();
    }
}
