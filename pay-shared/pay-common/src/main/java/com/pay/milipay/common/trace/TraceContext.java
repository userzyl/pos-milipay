package com.pay.milipay.common.trace;

import java.util.concurrent.ThreadLocalRandom;

/**
 * 请求级 trace/request 上下文。只由入口过滤器写入，禁止客户端参数决定。
 */
public final class TraceContext {

    public record Snapshot(String traceId, String requestId) {
    }

    private static final ThreadLocal<Snapshot> HOLDER = new ThreadLocal<>();

    private TraceContext() {
    }

    public static Snapshot begin(String traceId, String requestId) {
        Snapshot snapshot = new Snapshot(
                isBlank(traceId) ? generate("tr") : traceId,
                isBlank(requestId) ? generate("req") : requestId);
        HOLDER.set(snapshot);
        return snapshot;
    }

    public static Snapshot current() {
        return HOLDER.get();
    }

    public static String traceId() {
        Snapshot snapshot = HOLDER.get();
        return snapshot == null ? null : snapshot.traceId();
    }

    public static String requestId() {
        Snapshot snapshot = HOLDER.get();
        return snapshot == null ? null : snapshot.requestId();
    }

    public static String requireRequestId() {
        String requestId = requestId();
        if (requestId == null) {
            throw new IllegalStateException("request context is missing");
        }
        return requestId;
    }

    public static void clear() {
        HOLDER.remove();
    }

    public static String newId(String prefix) {
        return generate(prefix);
    }

    private static String generate(String prefix) {
        long random = ThreadLocalRandom.current().nextLong(0, 1_000_000_000_000_000L);
        return prefix + "_" + Long.toString(System.currentTimeMillis(), 36) + "_" + Long.toString(random, 36);
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
