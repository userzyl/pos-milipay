package com.pay.milipay.channel.service;

import java.util.Map;
import java.util.Set;

/**
 * 号源状态机（01/07-1 §3.1/§3.2）。状态只允许按此表流转；
 * 上线四要素校验在服务层执行，本类只判断状态合法性。
 */
public final class SourceStatusRules {

    private static final Map<String, Set<String>> ALLOWED = Map.of(
            "NOT_EFFECTIVE", Set.of("EFFECTIVE", "SUSPENDED", "OFFLINE"),
            "EFFECTIVE", Set.of("WARNING", "SUSPENDED", "OFFLINE"),
            "WARNING", Set.of("EFFECTIVE", "SUSPENDED", "OFFLINE"),
            "SUSPENDED", Set.of("EFFECTIVE", "OFFLINE"),
            "OFFLINE", Set.of("NOT_EFFECTIVE", "EFFECTIVE"));

    private SourceStatusRules() {
    }

    public static boolean canTransition(String from, String to) {
        return from != null && to != null && ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    public static Set<String> nextStates(String from) {
        return ALLOWED.getOrDefault(from, Set.of());
    }
}
