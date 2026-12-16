package com.pay.milipay.govern.domain.lifecycle;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * §5.5.6（第 1661–1672 行）注销六闸。
 *
 * <p>核心断言：<b>六项缺一项即拒绝</b>；未判定的闸门按不通过处理（fail-closed）；
 * 闸门 6 无法结清时只能转长期停用，不能以"客户放弃"跳过。</p>
 */
class CancellationGatesTest {

    private static List<CancellationGates.GateResult> allPass() {
        return List.of(
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_UNSETTLED_PAYMENT),
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_UNSETTLED_REFUND),
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_UNSETTLED_SPLIT),
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_UNPAID_PROFIT),
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_LEGAL_HOLD_OR_DISPUTE),
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_UNSETTLED_FINANCE));
    }

    @Test
    void sixGatesAllPassAllowsCancellation() {
        CancellationGates.Verdict verdict = CancellationGates.evaluate(allPass());

        assertThat(verdict.allowed()).isTrue();
        assertThat(verdict.failed()).isEmpty();
        assertThat(verdict.results()).hasSize(6);
        assertThat(verdict.summary()).contains("六闸全部通过");
    }

    @Test
    void anySingleGateFailureBlocksCancellation() {
        for (CancellationGates.Gate gate : CancellationGates.Gate.values()) {
            List<CancellationGates.GateResult> results = new java.util.ArrayList<>(allPass());
            results.removeIf(r -> r.gate() == gate);
            results.add(CancellationGates.GateResult.fail(gate,
                    List.of("单号X 金额100 归属人u1"), "拒绝注销"));

            CancellationGates.Verdict verdict = CancellationGates.evaluate(results);

            assertThat(verdict.allowed()).as("闸门 %s 单独失败必须拒绝", gate).isFalse();
            assertThat(verdict.failed()).hasSize(1);
        }
    }

    @Test
    void missingGateIsTreatedAsFailed() {
        // 漏传一个闸门不能当通过
        List<CancellationGates.GateResult> partial = List.of(
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_UNSETTLED_PAYMENT));

        CancellationGates.Verdict verdict = CancellationGates.evaluate(partial);

        assertThat(verdict.allowed()).isFalse();
        assertThat(verdict.failed()).hasSize(5);
        assertThat(verdict.summary()).contains("闸门未判定");
    }

    @Test
    void nullResultsFailsClosed() {
        CancellationGates.Verdict verdict = CancellationGates.evaluate(null);

        assertThat(verdict.allowed()).isFalse();
        assertThat(verdict.failed()).hasSize(6);
    }

    @Test
    void summaryListsItemsAndOwner() {
        List<CancellationGates.GateResult> results = new java.util.ArrayList<>(allPass());
        results.removeIf(r -> r.gate() == CancellationGates.Gate.NO_UNSETTLED_SPLIT);
        results.add(CancellationGates.GateResult.fail(
                CancellationGates.Gate.NO_UNSETTLED_SPLIT,
                List.of("SP001 200 归属人:财务张三"),
                "3 笔待分账"));

        String summary = CancellationGates.evaluate(results).summary();

        assertThat(summary).contains("无未结分账");
        assertThat(summary).contains("SP001 200 归属人:财务张三");
        assertThat(summary).contains("3 笔待分账");
    }

    @Test
    void gateNumbersMatchDocumentOrder() {
        assertThat(CancellationGates.Gate.NO_UNSETTLED_PAYMENT.no()).isEqualTo(1);
        assertThat(CancellationGates.Gate.NO_UNSETTLED_REFUND.no()).isEqualTo(2);
        assertThat(CancellationGates.Gate.NO_UNSETTLED_SPLIT.no()).isEqualTo(3);
        assertThat(CancellationGates.Gate.NO_UNPAID_PROFIT.no()).isEqualTo(4);
        assertThat(CancellationGates.Gate.NO_LEGAL_HOLD_OR_DISPUTE.no()).isEqualTo(5);
        assertThat(CancellationGates.Gate.NO_UNSETTLED_FINANCE.no()).isEqualTo(6);
    }

    @Test
    void financeGateFallbackIsLongTermSuspendNotWaiver() {
        // 第 1668/1670 行：不得以"客户放弃"跳过
        assertThat(CancellationGates.financeGateFallback())
                .contains("转长期停用")
                .contains("§5.5.8")
                .contains("不允许以客户放弃跳过");
    }

    @Test
    void resultsAreNormalizedByGateOrder() {
        // 乱序传入也要按 1..6 归一，便于展示
        List<CancellationGates.GateResult> shuffled = List.of(
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_UNSETTLED_FINANCE),
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_UNSETTLED_PAYMENT),
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_UNSETTLED_REFUND),
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_UNSETTLED_SPLIT),
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_UNPAID_PROFIT),
                CancellationGates.GateResult.pass(CancellationGates.Gate.NO_LEGAL_HOLD_OR_DISPUTE));

        List<CancellationGates.GateResult> ordered = CancellationGates.evaluate(shuffled).results();

        assertThat(ordered).extracting(r -> r.gate().no())
                .containsExactly(1, 2, 3, 4, 5, 6);
    }
}
