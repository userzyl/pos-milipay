package com.pay.milipay.settle.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import java.util.List;
import org.junit.jupiter.api.Test;

/** §5.7.4 / DEV-12：逐级递减允许相等，只有倒挂才拒绝。 */
class ProfitChainValidatorTest {

    private static ProfitChainValidator.LevelShare share(int level, int bp, long amount) {
        return new ProfitChainValidator.LevelShare(level, bp, amount);
    }

    @Test
    void equalRateIsAllowed() {
        // 原实现用 >= 判断，把相等判成非法，导致合法配置保存失败
        ProfitChainValidator.validate(
                List.of(share(1, 15, 30L), share(2, 15, 30L)), 100L);
    }

    @Test
    void strictlyDecreasingIsAllowed() {
        ProfitChainValidator.validate(
                List.of(share(1, 15, 30L), share(2, 10, 20L), share(3, 5, 10L)), 100L);
    }

    @Test
    void invertedRateIsRejected() {
        assertThatThrownBy(() -> ProfitChainValidator.validate(
                List.of(share(1, 10, 20L), share(2, 15, 30L)), 100L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("逐级递减");
    }

    @Test
    void moreThanThreeLevelsIsRejected() {
        assertThatThrownBy(() -> ProfitChainValidator.validate(
                List.of(share(1, 15, 10L), share(2, 10, 10L), share(3, 5, 10L),
                        share(4, 1, 10L)), 100L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("1–3 级");
    }

    @Test
    void sumExceedingEntitlementIsRejected() {
        assertThatThrownBy(() -> ProfitChainValidator.validate(
                List.of(share(1, 15, 60L), share(2, 10, 60L)), 100L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("超过服务商应得");
    }

    @Test
    void levelsMustBeContinuous() {
        assertThatThrownBy(() -> ProfitChainValidator.validate(
                List.of(share(1, 15, 10L), share(3, 5, 10L)), 100L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("连续递增");
    }

    // ===== 边界补充（B-28 已完成实现，本轮只补覆盖） =====

    @Test
    void singleLevelIsAllowed() {
        ProfitChainValidator.validate(List.of(share(1, 30, 50L)), 100L);
    }

    @Test
    void emptyChainIsRejected() {
        assertThatThrownBy(() -> ProfitChainValidator.validate(List.of(), 100L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("1–3 级");
    }

    @Test
    void nullChainIsRejected() {
        assertThatThrownBy(() -> ProfitChainValidator.validate(null, 100L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("1–3 级");
    }

    @Test
    void negativeEntitlementIsRejected() {
        assertThatThrownBy(() -> ProfitChainValidator.validate(
                List.of(share(1, 15, 10L)), -1L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("服务商应得不能为负");
    }

    @Test
    void zeroEntitlementWithZeroSharesIsAllowed() {
        // 零分润是合法配置，不应因"合计 == 应得"被拒
        ProfitChainValidator.validate(List.of(share(1, 0, 0L)), 0L);
    }

    @Test
    void rateBelowZeroIsRejected() {
        assertThatThrownBy(() -> ProfitChainValidator.validate(
                List.of(share(1, -1, 10L)), 100L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("0–10000bp");
    }

    @Test
    void rateAbove10000IsRejected() {
        assertThatThrownBy(() -> ProfitChainValidator.validate(
                List.of(share(1, 10001, 10L)), 100L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("0–10000bp");
    }

    @Test
    void rateExactly10000IsAllowed() {
        ProfitChainValidator.validate(List.of(share(1, 10000, 100L)), 100L);
    }

    @Test
    void negativeAmountActsAsReversal() {
        // §5.7.4 允许负数做冲减；冲减后合计仍不得超应得
        ProfitChainValidator.validate(
                List.of(share(1, 15, 80L), share(2, 15, -30L)), 100L);
    }

    @Test
    void sumExactlyEqualToEntitlementIsAllowed() {
        ProfitChainValidator.validate(
                List.of(share(1, 15, 60L), share(2, 10, 40L)), 100L);
    }

    @Test
    void threeLevelsWithEqualRatesIsAllowed() {
        ProfitChainValidator.validate(
                List.of(share(1, 20, 10L), share(2, 20, 10L), share(3, 20, 10L)), 100L);
    }

    @Test
    void levelStartingAtTwoIsRejected() {
        assertThatThrownBy(() -> ProfitChainValidator.validate(
                List.of(share(2, 15, 10L)), 100L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("连续递增");
    }
}
