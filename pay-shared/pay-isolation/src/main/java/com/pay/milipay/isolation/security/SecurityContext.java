package com.pay.milipay.isolation.security;

/**
 * 请求级安全上下文。只由入口令牌闸写入，禁止 Controller 从参数拼装。
 */
public final class SecurityContext {

    private static final ThreadLocal<TokenClaims> HOLDER = new ThreadLocal<>();

    private SecurityContext() {
    }

    public static void set(TokenClaims claims) {
        HOLDER.set(claims);
    }

    public static TokenClaims claims() {
        return HOLDER.get();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
