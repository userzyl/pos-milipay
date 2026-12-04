package com.pay.milipay.kernel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.kernel.money.SplitAllocator;
import com.pay.milipay.kernel.money.SplitAllocator.SplitResult;
import com.pay.milipay.kernel.money.SplitAllocator.SplitShare;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SplitAllocatorTest {

    @Test
    void exact_split_keeps_total() {
        SplitResult result = SplitAllocator.allocate(10_000L, List.of(
                new SplitShare("A", 6_000, null),
                new SplitShare("B", 4_000, null)));
        assertThat(result.allocations()).extracting(a -> a.amountFen()).containsExactly(6_000L, 4_000L);
        assertThat(result.tailFen()).isZero();
    }

    @Test
    void tail_goes_to_last_ratio_receiver() {
        SplitResult result = SplitAllocator.allocate(100L, List.of(
                new SplitShare("A", 3_333, null),
                new SplitShare("B", 3_333, null),
                new SplitShare("C", 3_334, null)));
        assertThat(result.allocations()).extracting(a -> a.amountFen()).containsExactly(33L, 33L, 34L);
        assertThat(result.allocations().stream().mapToLong(a -> a.amountFen()).sum()).isEqualTo(100L);
        assertThat(result.tailReceiverNo()).isEqualTo("C");
    }

    @Test
    void fixed_and_ratio_can_mix() {
        SplitResult result = SplitAllocator.allocate(1_000L, List.of(
                new SplitShare("FIXED", null, 200L),
                new SplitShare("RATIO", 5_000, null)));
        assertThat(result.allocations()).extracting(a -> a.amountFen()).containsExactly(200L, 800L);
    }

    @Test
    void invalid_shares_are_rejected() {
        assertThatThrownBy(() -> new SplitShare("A", 100, 100L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SplitShare("A", null, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SplitAllocator.allocate(100L, List.of(
                new SplitShare("A", 6_000, null),
                new SplitShare("B", 5_000, null))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SplitAllocator.allocate(100L, List.of(
                new SplitShare("A", null, 60L),
                new SplitShare("A", null, 40L))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void random_splits_always_sum_to_total() {
        Random random = new Random(20261204L);
        for (int i = 0; i < 2_000; i++) {
            long total = 1 + random.nextInt(10_000_000);
            int first = 1 + random.nextInt(9_998);
            int second = 1 + random.nextInt(10_000 - first - 1);
            int third = 10_000 - first - second;
            SplitResult result = SplitAllocator.allocate(total, List.of(
                    new SplitShare("A", first, null),
                    new SplitShare("B", second, null),
                    new SplitShare("C", third, null)));
            long sum = result.allocations().stream().mapToLong(a -> a.amountFen()).sum();
            assertThat(sum).isEqualTo(total);
            assertThat(result.allocations()).allSatisfy(a -> assertThat(a.amountFen()).isNotNegative());
        }
    }
}
