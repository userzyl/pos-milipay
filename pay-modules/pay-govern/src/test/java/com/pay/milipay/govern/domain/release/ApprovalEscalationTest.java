package com.pay.milipay.govern.domain.release;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.error.BizException;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/**
 * §15.1（第 3213 行）B-25 审批节点超时升级。
 *
 * <p>最关键的断言是 <b>粒度</b>：4 小时是"节点停留"不是"单据停留"。
 * 多节点会签时，第 2 节点刚进入 30 分钟就不能升级，哪怕单据已存在 6 小时。</p>
 */
class ApprovalEscalationTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 9, 12, 0);

    private static ApprovalEscalation.NodeState node(LocalDateTime enteredAt,
                                                     LocalDateTime createdAt,
                                                     LocalDateTime decidedAt,
                                                     LocalDateTime escalatedAt) {
        return new ApprovalEscalation.NodeState("N1", "AP1", 1, "FINANCE",
                null, enteredAt, createdAt, decidedAt, escalatedAt, null);
    }

    @Test
    void thresholdIsFourHours() {
        assertThat(ApprovalEscalation.ESCALATE_AFTER_HOURS).isEqualTo(4);
    }

    @Test
    void underFourHoursNotEscalated() {
        // 239 分钟未到阈值
        ApprovalEscalation.NodeState n = node(NOW.minusMinutes(239), NOW.minusMinutes(239),
                null, null);

        assertThat(ApprovalEscalation.evaluate(n, NOW).shouldEscalate()).isFalse();
    }

    @Test
    void exactlyFourHoursNotEscalated() {
        // 文档是"超 4 小时"，正好 4 小时不升级（严格大于）
        ApprovalEscalation.NodeState n = node(NOW.minusHours(4), NOW.minusHours(4), null, null);

        assertThat(ApprovalEscalation.evaluate(n, NOW).shouldEscalate()).isFalse();
    }

    @Test
    void overFourHoursEscalated() {
        ApprovalEscalation.NodeState n = node(NOW.minusMinutes(241), NOW.minusMinutes(241),
                null, null);

        ApprovalEscalation.Decision decision = ApprovalEscalation.evaluate(n, NOW);

        assertThat(decision.shouldEscalate()).isTrue();
        assertThat(decision.reason()).contains("4");
    }

    @Test
    void secondNodeJustEnteredIsNotEscalatedEvenIfOrderIsOld() {
        // 核心断言：单据 6 小时前创建，但第 2 节点 30 分钟前才进入 → 不升级。
        // 若把 escalated_at 加在 approval_order 上，这里会误触发。
        ApprovalEscalation.NodeState secondNode = node(
                NOW.minusMinutes(30),   // 节点进入
                NOW.minusHours(6),      // 单据创建
                null, null);

        assertThat(ApprovalEscalation.evaluate(secondNode, NOW).shouldEscalate()).isFalse();
    }

    @Test
    void enteredAtTakesPriorityOverCreatedAt() {
        ApprovalEscalation.NodeState n = node(NOW.minusMinutes(10), NOW.minusHours(10),
                null, null);

        assertThat(ApprovalEscalation.timerStart(n)).isEqualTo(NOW.minusMinutes(10));
    }

    @Test
    void fallsBackToCreatedAtWhenEnteredAtMissing() {
        // 兼容 entered_at 列上线前的存量节点：不能因为新列为空就永不升级
        ApprovalEscalation.NodeState n = node(null, NOW.minusHours(5), null, null);

        assertThat(ApprovalEscalation.timerStart(n)).isEqualTo(NOW.minusHours(5));
        assertThat(ApprovalEscalation.evaluate(n, NOW).shouldEscalate()).isTrue();
    }

    @Test
    void decidedNodeNotEscalated() {
        ApprovalEscalation.NodeState n = node(NOW.minusHours(10), NOW.minusHours(10),
                NOW.minusHours(9), null);

        assertThat(ApprovalEscalation.evaluate(n, NOW).shouldEscalate()).isFalse();
        assertThat(ApprovalEscalation.evaluate(n, NOW).reason()).contains("已决");
    }

    @Test
    void alreadyEscalatedNotEscalatedAgain() {
        // 防重复：否则每轮扫描都会再升一级，单据被无限上推
        ApprovalEscalation.NodeState n = node(NOW.minusHours(10), NOW.minusHours(10),
                null, NOW.minusHours(5));

        assertThat(ApprovalEscalation.evaluate(n, NOW).shouldEscalate()).isFalse();
        assertThat(ApprovalEscalation.evaluate(n, NOW).reason()).contains("已升级");
    }

    @Test
    void assertNotEscalatedRejectsRepeat() {
        ApprovalEscalation.NodeState n = node(NOW.minusHours(10), NOW.minusHours(10),
                null, NOW.minusHours(5));

        assertThatThrownBy(() -> ApprovalEscalation.assertNotEscalated(n))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("重复升级");
    }

    @Test
    void missingTimerStartNotEscalated() {
        ApprovalEscalation.NodeState n = node(null, null, null, null);

        assertThat(ApprovalEscalation.evaluate(n, NOW).shouldEscalate()).isFalse();
        assertThat(ApprovalEscalation.dwell(n, NOW)).isNull();
    }

    @Test
    void nullNodeSafe() {
        assertThat(ApprovalEscalation.evaluate(null, NOW).shouldEscalate()).isFalse();
    }

    @Test
    void escalateTargetRoleUsesLeadSuffix() {
        assertThat(ApprovalEscalation.escalateTargetRole("FINANCE")).isEqualTo("FINANCE_LEAD");
    }

    @Test
    void escalateTargetRoleForAdminStaysAdmin() {
        // 已是最高层，升无可升；但 escalate_to 仍记录留痕
        assertThat(ApprovalEscalation.escalateTargetRole("ADMIN")).isEqualTo("ADMIN");
        assertThat(ApprovalEscalation.escalateTargetRole(null)).isEqualTo("ADMIN");
    }

    @Test
    void dwellComputedInMinutes() {
        ApprovalEscalation.NodeState n = node(NOW.minusMinutes(150), NOW.minusMinutes(150),
                null, null);

        assertThat(ApprovalEscalation.dwell(n, NOW).toMinutes()).isEqualTo(150L);
    }
}
