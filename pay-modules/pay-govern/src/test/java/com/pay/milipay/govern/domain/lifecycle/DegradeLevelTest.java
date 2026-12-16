package com.pay.milipay.govern.domain.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * §14.2（第 3104–3114 行）四档停机。
 *
 * <p>这组用例锁死<b>档位边界</b>（1–7 / 8–15 / 16–30 / >30）与三条纪律
 * （升 L4 人工确认、L3 不停交易、L4 只停"新"），以及 §14.3 的四类永不停能力位。</p>
 */
class DegradeLevelTest {

    @Test
    void noOverdueIsL0() {
        assertThat(DegradeLevel.ofOverdueDays(0)).isEqualTo(DegradeLevel.L0);
        assertThat(DegradeLevel.ofOverdueDays(-5)).isEqualTo(DegradeLevel.L0);
    }

    @Test
    void overdue1To7IsL1() {
        assertThat(DegradeLevel.ofOverdueDays(1)).isEqualTo(DegradeLevel.L1);
        assertThat(DegradeLevel.ofOverdueDays(7)).isEqualTo(DegradeLevel.L1);
    }

    @Test
    void overdue8To15IsL2() {
        assertThat(DegradeLevel.ofOverdueDays(8)).isEqualTo(DegradeLevel.L2);
        assertThat(DegradeLevel.ofOverdueDays(15)).isEqualTo(DegradeLevel.L2);
    }

    @Test
    void overdue16To30IsL3() {
        assertThat(DegradeLevel.ofOverdueDays(16)).isEqualTo(DegradeLevel.L3);
        assertThat(DegradeLevel.ofOverdueDays(30)).isEqualTo(DegradeLevel.L3);
    }

    @Test
    void overdueAbove30IsL4() {
        // v1 计划曾写成 ">90 天→L4"，文档是 ">30 天"（第 3110 行）
        assertThat(DegradeLevel.ofOverdueDays(31)).isEqualTo(DegradeLevel.L4);
        assertThat(DegradeLevel.ofOverdueDays(90)).isEqualTo(DegradeLevel.L4);
        assertThat(DegradeLevel.ofOverdueDays(365)).isEqualTo(DegradeLevel.L4);
    }

    @Test
    void boundaryValuesAreNotOffByOne() {
        assertThat(DegradeLevel.ofOverdueDays(7)).isEqualTo(DegradeLevel.L1);
        assertThat(DegradeLevel.ofOverdueDays(8)).isEqualTo(DegradeLevel.L2);
        assertThat(DegradeLevel.ofOverdueDays(15)).isEqualTo(DegradeLevel.L2);
        assertThat(DegradeLevel.ofOverdueDays(16)).isEqualTo(DegradeLevel.L3);
        assertThat(DegradeLevel.ofOverdueDays(30)).isEqualTo(DegradeLevel.L3);
        assertThat(DegradeLevel.ofOverdueDays(31)).isEqualTo(DegradeLevel.L4);
    }

    @Test
    void l1StopsNothing() {
        // 第 3107 行："不停任何能力，仅横幅 + 每日提醒"
        DegradeLevel l1 = DegradeLevel.L1;
        assertThat(l1.notificationOnly()).isTrue();
        assertThat(l1.stopsNewOnboarding()).isFalse();
        assertThat(l1.stopsBackOfficeNonMoneyWrite()).isFalse();
        assertThat(l1.stopsNewTrade()).isFalse();
    }

    @Test
    void l2OnlyStopsNewOnboarding() {
        // 第 3108 行：只停新增商户 / 号源 / 应用；存量交易全能力
        DegradeLevel l2 = DegradeLevel.L2;
        assertThat(l2.stopsNewOnboarding()).isTrue();
        assertThat(l2.stopsBackOfficeNonMoneyWrite()).isFalse();
        assertThat(l2.stopsNewTrade()).isFalse();
        assertThat(l2.tradeStillAllowed()).isTrue();
    }

    @Test
    void l3StopsBackOfficeButNotTrade() {
        // 第 3109、3112 行：停后台非资金写，但交易不停（切断收款会让商户无法还款）
        DegradeLevel l3 = DegradeLevel.L3;
        assertThat(l3.stopsBackOfficeNonMoneyWrite()).isTrue();
        assertThat(l3.stopsNewTrade()).isFalse();
        assertThat(l3.tradeStillAllowed()).isTrue();
    }

    @Test
    void l3BackOfficeRefundStillAllowedWithDualReview() {
        // 第 3109 行：后台退款保留，但每笔双人复核、限额、留痕
        assertThat(DegradeLevel.L3.backOfficeRefundNeedsDualReview()).isTrue();
        assertThat(DegradeLevel.L3.capabilityAllowed(DegradeLevel.Capability.REFUND)).isTrue();
    }

    @Test
    void l4StopsNewTradeOnly() {
        DegradeLevel l4 = DegradeLevel.L4;
        assertThat(l4.stopsNewTrade()).isTrue();
        assertThat(l4.tradeStillAllowed()).isFalse();
        // "只停新"：在途处理仍可用
        assertThat(l4.capabilityAllowed(DegradeLevel.Capability.IN_FLIGHT)).isTrue();
    }

    @Test
    void l4RequiresManualConfirmation() {
        // 第 3114 行：系统可自动升到 L3，升 L4 必须人工确认
        assertThat(DegradeLevel.L4.requiresManualConfirmOnEnter()).isTrue();
        assertThat(DegradeLevel.L3.requiresManualConfirmOnEnter()).isFalse();
    }

    @Test
    void autoUpgradeToL3AllowedButL4RequiresManual() {
        assertThat(DegradeLevel.L0.canAutoTransitionTo(DegradeLevel.L1, false)).isTrue();
        assertThat(DegradeLevel.L1.canAutoTransitionTo(DegradeLevel.L2, false)).isTrue();
        assertThat(DegradeLevel.L2.canAutoTransitionTo(DegradeLevel.L3, false)).isTrue();
        // 升 L4 未人工确认 → 拒绝
        assertThat(DegradeLevel.L3.canAutoTransitionTo(DegradeLevel.L4, false)).isFalse();
        assertThat(DegradeLevel.L3.canAutoTransitionTo(DegradeLevel.L4, true)).isTrue();
    }

    @Test
    void downgradeIsAlwaysAllowedOnPayment() {
        // 缴费即归位，不等账期，任意跨度
        assertThat(DegradeLevel.L4.canAutoTransitionTo(DegradeLevel.L0, false)).isTrue();
        assertThat(DegradeLevel.L3.canAutoTransitionTo(DegradeLevel.L0, false)).isTrue();
        assertThat(DegradeLevel.L1.canAutoTransitionTo(DegradeLevel.L0, false)).isTrue();
    }

    @Test
    void fourCapabilitiesNeverStopAtAnyLevel() {
        // §14.3（第 3116–3123 行）四类永不停
        for (DegradeLevel level : DegradeLevel.values()) {
            for (DegradeLevel.Capability capability : DegradeLevel.Capability.values()) {
                assertThat(level.capabilityAllowed(capability))
                        .as("%s 的 %s 必须可用", level, capability)
                        .isTrue();
            }
        }
    }

    @Test
    void alwaysOnCapabilitiesCoversAllFour() {
        assertThat(DegradeLevel.alwaysOnCapabilities())
                .containsExactlyInAnyOrder(DegradeLevel.Capability.REFUND,
                        DegradeLevel.Capability.RECON,
                        DegradeLevel.Capability.IN_FLIGHT,
                        DegradeLevel.Capability.BOOKING_AND_SETTLE);
    }

    @Test
    void dueDateBasedLevelMatchesOverdueDays() {
        LocalDate due = LocalDate.of(2026, 12, 1);
        assertThat(DegradeLevel.of(due, due)).isEqualTo(DegradeLevel.L0);
        assertThat(DegradeLevel.of(due, due.plusDays(3))).isEqualTo(DegradeLevel.L1);
        assertThat(DegradeLevel.of(due, due.plusDays(10))).isEqualTo(DegradeLevel.L2);
        assertThat(DegradeLevel.of(due, due.plusDays(20))).isEqualTo(DegradeLevel.L3);
        assertThat(DegradeLevel.of(due, due.plusDays(31))).isEqualTo(DegradeLevel.L4);
    }

    @Test
    void nullDatesFallToL0() {
        assertThat(DegradeLevel.of(null, LocalDate.now())).isEqualTo(DegradeLevel.L0);
        assertThat(DegradeLevel.of(LocalDate.now(), null)).isEqualTo(DegradeLevel.L0);
    }

    @Test
    void capabilitiesCoverRefundReconInFlightBooking() {
        // 与文档 §14.3 四行一一对应
        assertThat(List.of(DegradeLevel.Capability.values())).hasSize(4);
    }
}
