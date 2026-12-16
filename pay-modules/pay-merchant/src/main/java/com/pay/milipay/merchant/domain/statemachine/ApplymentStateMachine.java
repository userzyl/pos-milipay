package com.pay.milipay.merchant.domain.statemachine;

import java.util.Map;
import java.util.Set;

/**
 * 进件七步状态机（01/07-3 §3.1 / 02/04）：
 * SUBMITTED→REVIEWING→REPORTING→APPROVED→ACTIVATED；SUPPLEMENT 可回 REVIEWING。
 *
 * <p>S04（§6.3 进件七步 + §4.13.2 驳回补件）：REJECTED 不再是终态——
 * 补正被驳回资料后允许 REJECTED→SUBMITTED 重新提交（重入渠道 ② 步，
 * business_code 沿用同一编号）；ACTIVATED 仍为唯一终态。不新增状态值。</p>
 */
public final class ApplymentStateMachine {

    private static final Map<String, Set<String>> ALLOWED = Map.of(
            "SUBMITTED", Set.of("REVIEWING", "REJECTED"),
            "REVIEWING", Set.of("REPORTING", "SUPPLEMENT", "REJECTED"),
            "REPORTING", Set.of("APPROVED", "SUPPLEMENT", "REJECTED"),
            "SUPPLEMENT", Set.of("REVIEWING", "REJECTED"),
            "APPROVED", Set.of("ACTIVATED"),
            "REJECTED", Set.of("SUBMITTED"),
            "ACTIVATED", Set.of());

    private ApplymentStateMachine() {
    }

    public static boolean canTransition(String from, String to) {
        return from != null && to != null && ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    public static Set<String> nextStates(String from) {
        return ALLOWED.getOrDefault(from, Set.of());
    }
}
