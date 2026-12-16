package com.pay.milipay.govern.domain.lifecycle;

import java.util.ArrayList;
import java.util.List;

/**
 * §5.5.6（第 1661–1672 行）注销六道闸门。
 *
 * <p>六项逐条判定，<b>缺一项即拒绝注销</b>。最容易犯的错是用"在途"代替六闸
 * （第 1670 行明确警告）：分润"待发放"、分账"待分账"、财务应收都<b>不算在途</b>，
 * 但都必须拦在注销之外。只用"在途"做闸门会放过大量未结事项。</p>
 *
 * <p>闸门 6 是财务出口：无法结清的不得注销，转长期停用并按 §5.5.8 处置，
 * <b>不允许以"客户放弃"跳过</b>（第 1670 行）。</p>
 */
public final class CancellationGates {

    private CancellationGates() {
    }

    /** 闸门序号与名称，与文档表格一一对应。 */
    public enum Gate {
        NO_UNSETTLED_PAYMENT(1, "无未收敛支付"),
        NO_UNSETTLED_REFUND(2, "无未收敛退款"),
        NO_UNSETTLED_SPLIT(3, "无未结分账"),
        NO_UNPAID_PROFIT(4, "无未发放分润"),
        NO_LEGAL_HOLD_OR_DISPUTE(5, "无司法保全、无未结争议"),
        NO_UNSETTLED_FINANCE(6, "无未结财务事项");

        private final int no;
        private final String label;

        Gate(int no, String label) {
            this.no = no;
            this.label = label;
        }

        public int no() {
            return no;
        }

        public String label() {
            return label;
        }
    }

    /**
     * 单闸结果。
     *
     * @param gate     闸门
     * @param passed   是否通过
     * @param items    未结项清单（单号 + 金额 + 归属人），用于"列出清单与归属人"
     * @param note     不通过时的处置说明
     */
    public record GateResult(Gate gate, boolean passed, List<String> items, String note) {

        public GateResult {
            items = items == null ? List.of() : List.copyOf(items);
        }

        public static GateResult pass(Gate gate) {
            return new GateResult(gate, true, List.of(), null);
        }

        public static GateResult fail(Gate gate, List<String> items, String note) {
            return new GateResult(gate, false, items, note);
        }
    }

    /** 六闸整体结论。 */
    public record Verdict(boolean allowed, List<GateResult> results) {

        public Verdict {
            results = results == null ? List.of() : List.copyOf(results);
        }

        public List<GateResult> failed() {
            return results.stream().filter(r -> !r.passed()).toList();
        }

        /** 不通过项的中文摘要，直接用于接口错误信息（必须含归属人，不能只说"不通过"）。 */
        public String summary() {
            List<GateResult> bad = failed();
            if (bad.isEmpty()) {
                return "六闸全部通过";
            }
            StringBuilder builder = new StringBuilder("注销被拒绝：");
            for (GateResult result : bad) {
                builder.append('[').append(result.gate().no()).append(' ')
                        .append(result.gate().label()).append("] ");
                if (result.note() != null && !result.note().isBlank()) {
                    builder.append(result.note()).append(' ');
                }
                if (!result.items().isEmpty()) {
                    builder.append("未结清单: ").append(String.join("；", result.items())).append(' ');
                }
            }
            return builder.toString().trim();
        }
    }

    /**
     * 汇总六闸。调用方必须提供全部六项结果——缺项按不通过处理，
     * 避免"漏传一个闸门就当通过"。
     *
     * @param results 六闸结果（可乱序，按 Gate 序号归一）
     */
    public static Verdict evaluate(List<GateResult> results) {
        List<GateResult> provided = results == null ? List.of() : results;
        List<GateResult> normalized = new ArrayList<>();
        for (Gate gate : Gate.values()) {
            GateResult found = provided.stream()
                    .filter(r -> r != null && r.gate() == gate)
                    .findFirst()
                    .orElse(null);
            if (found == null) {
                // 缺项 fail-closed：没判过不等于通过
                normalized.add(GateResult.fail(gate, List.of(),
                        "闸门未判定，按未通过处理"));
            } else {
                normalized.add(found);
            }
        }
        boolean allowed = normalized.stream().allMatch(GateResult::passed);
        return new Verdict(allowed, normalized);
    }

    /**
     * 闸门 6 不通过时的处置口径（第 1668、1670 行）：
     * <b>转长期停用 + §5.5.8</b>，不得以"客户放弃"跳过。
     */
    public static String financeGateFallback() {
        return "转长期停用并按 §5.5.8 处置；不可结清的不得注销，不允许以客户放弃跳过";
    }
}
