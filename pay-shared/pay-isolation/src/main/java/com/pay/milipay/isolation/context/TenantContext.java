package com.pay.milipay.isolation.context;

/**
 * 租户上下文，只能由过滤器/平台按消息头恢复，禁止客户端自行写入。
 */
public final class TenantContext {

    private static final ThreadLocal<TenantPrincipal> HOLDER = new ThreadLocal<>();

    private TenantContext() {
    }

    public static void set(TenantPrincipal principal) {
        HOLDER.set(principal);
    }

    public static TenantPrincipal current() {
        return HOLDER.get();
    }

    /**
     * fail-closed：调用方必须能直接阻断，防止吞异常造成数据串号。
     */
    public static TenantPrincipal require() {
        TenantPrincipal principal = HOLDER.get();
        if (principal == null) {
            throw new IllegalStateException("tenant context is missing (fail-closed)");
        }
        return principal;
    }

    /**
     * 在指定主体下执行（M04 回调：验签主体 → 订单租户主体），执行结束恢复原主体。
     * 不得跨线程传递；异常照常抛出，保证调用方能看到失败。
     */
    public static void runAs(TenantPrincipal principal, Runnable action) {
        TenantPrincipal previous = HOLDER.get();
        HOLDER.set(principal);
        try {
            action.run();
        } finally {
            if (previous == null) {
                HOLDER.remove();
            } else {
                HOLDER.set(previous);
            }
        }
    }

    public static void clear() {
        HOLDER.remove();
    }
}
