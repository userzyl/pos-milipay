package com.pay.milipay.merchant.service;

import java.util.Map;
import java.util.Set;

/**
 * 进件七步状态机（01/07-3 §3.1 / 02/04）：
 * SUBMITTED→REVIEWING→REPORTING→APPROVED→ACTIVATED；SUPPLEMENT 可回 REVIEWING；
 * REJECTED/ACTIVATED 为终态，任何非法流转拒绝。
 */
public final class ApplymentStateMachine {

    private static final Map<String, Set<String>> ALLOWED = Map.of(
            "SUBMITTED", Set.of("REVIEWING", "REJECTED"),
            "REVIEWING", Set.of("REPORTING", "SUPPLEMENT", "REJECTED"),
            "REPORTING", Set.of("APPROVED", "SUPPLEMENT", "REJECTED"),
            "SUPPLEMENT", Set.of("REVIEWING", "REJECTED"),
            "APPROVED", Set.of("ACTIVATED"),
            "REJECTED", Set.of(),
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
