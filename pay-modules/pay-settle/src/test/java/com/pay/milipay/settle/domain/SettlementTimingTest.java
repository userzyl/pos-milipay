package com.pay.milipay.settle.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * §10.3（第 2756 行）B-23 结算时点：D1 与 T+1 是两个计日基准，取较晚者。
 *
 * <p>核心断言：对账延迟时以 T+1 为准；对账未完成（T 为空）必须拒绝，
 * 不能退回只用 D1。</p>
 */
class SettlementTimingTest {

    private static final LocalDate TRADE = LocalDate.of(2026, 12, 1);

    @Test
    void sameDayWhenReconCompletesNextDay() {
        // 正常情况：D-1 账单次日完成对账 → D1 与 T+1 同一天
        LocalDate effective = SettlementTiming.effectiveSettleDate(TRADE, TRADE);

        assertThat(effective).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(SettlementTiming.basisOf(TRADE, TRADE)).isEqualTo("D1=T+1");
    }

    @Test
    void reconDelayMakesT1Win() {
        // 渠道对账延迟两天完成 → T+1 晚于 D1，以较晚者为准
        LocalDate effective = SettlementTiming.effectiveSettleDate(TRADE, TRADE.plusDays(2));

        assertThat(effective).isEqualTo(LocalDate.of(2026, 12, 4));
        assertThat(SettlementTiming.basisOf(TRADE, TRADE.plusDays(2))).isEqualTo("T+1");
    }

    @Test
    void d1WinsWhenReconCompletesSameDay() {
        // 对账在交易当日就完成 → T+1 == D1 的前一天之后？T+1 早于 D1，则 D1 为准
        LocalDate effective = SettlementTiming.effectiveSettleDate(TRADE, TRADE.minusDays(1));

        assertThat(effective).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(SettlementTiming.basisOf(TRADE, TRADE.minusDays(1))).isEqualTo("D1");
    }

    @Test
    void missingReconDateIsRejected() {
        // 第 2756 行："未完成对账不得出结算单"
        assertThatThrownBy(() -> SettlementTiming.effectiveSettleDate(TRADE, null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("渠道对账未完成");
    }

    @Test
    void missingTradeDateIsRejected() {
        assertThatThrownBy(() -> SettlementTiming.effectiveSettleDate(null, TRADE))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("交易日");
    }

    @Test
    void earlySettlementIsRejected() {
        LocalDate effective = SettlementTiming.effectiveSettleDate(TRADE, TRADE.plusDays(2));

        assertThatThrownBy(() -> SettlementTiming.assertReached(effective, TRADE.plusDays(1)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未到生效结算日");
    }

    @Test
    void settlementAllowedOnEffectiveDate() {
        LocalDate effective = SettlementTiming.effectiveSettleDate(TRADE, TRADE.plusDays(2));

        SettlementTiming.assertReached(effective, effective);
    }

    @Test
    void crossingMonthBoundary() {
        // 12-31 交易 + 对账延迟 → 跨年
        LocalDate effective = SettlementTiming.effectiveSettleDate(
                LocalDate.of(2026, 12, 31), LocalDate.of(2027, 1, 2));

        assertThat(effective).isEqualTo(LocalDate.of(2027, 1, 3));
    }
}
