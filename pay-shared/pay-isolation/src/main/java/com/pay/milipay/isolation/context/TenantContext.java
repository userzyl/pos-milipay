package com.pay.milipay.isolation.context;

/**
 * 租户上下文。只允许由令牌解析/消息头恢复，禁止客户端参数写入。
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
     * fail-closed：拿不到上下文直接抛错，禁止以系统身份兜底。
     */
    public static TenantPrincipal require() {
        TenantPrincipal principal = HOLDER.get();
        if (principal == null) {
            throw new IllegalStateException("tenant context is missing (fail-closed)");
        }
        return principal;
    }

    public static void clear() {
        HOLDER.remove();
    }
}
