package com.pay.milipay.govern.domain.statemachine;

import java.util.Set;

/** 租户六态合法迁移；状态决策只在本类，service 只负责持久化与副作用。 */
public final class TenantLifecycleStateMachine {

    private TenantLifecycleStateMachine() {
    }

    public static boolean allowed(String from, String to) {
        if (from == null || to == null) {
            return false;
        }
        return switch (from) {
            case "TRIAL" -> Set.of("ACTIVE", "ARREARS", "CLOSED").contains(to);
            case "ACTIVE" -> Set.of("ARREARS", "FROZEN", "CLOSED").contains(to);
            case "ARREARS" -> Set.of("ACTIVE", "FROZEN", "CLOSED").contains(to);
            case "FROZEN" -> Set.of("ACTIVE", "CLOSED").contains(to);
            default -> false;
        };
    }
}
