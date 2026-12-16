package com.pay.milipay.adapters.spi;

import java.io.IOException;

/**
 * 通用指数退避重试（S11 / 09 §9.11 通用口径）。
 *
 * <p>只对<b>网络层可重试失败</b>重试：连接失败 / 读写超时（{@link IOException} 家族）、
 * HTTP 5xx（系统繁忙）、HTTP 429（限频）。且<b>只有幂等接口才允许接入</b>——
 * 查单、退款查询、账单与分账回退查询是 GET 读操作，可重试；
 * 下单 / 关单 / 退款 / 分账发起等资金动作不接本工具（重复提交会产生第二笔资金动作）。</p>
 *
 * <p>退避：初值 200ms、×2、最多重试 3 次（第 1 次请求失败后按 200/400/800ms 重试，
 * 最多共 4 次请求）。重试耗尽后返回最后一次可重试结果或抛最后一次异常，
 * 调用方沿用既有 SYSTEM_ERROR / UNKNOWN 收敛口径，不新增状态值。</p>
 *
 * <p>开关：默认开启；可用系统属性 {@code pay.adapters.network-retry=false} 关闭，
 * 或运行时 {@link #setEnabled(boolean)}（本地排障用）。JVM 级开关，不落库。</p>
 */
public final class NetworkRetry {

    /** 开关系统属性名；值为 "false" 时默认关闭（默认开）。 */
    public static final String ENABLE_PROPERTY = "pay.adapters.network-retry";

    /** 初值退避毫秒；包内可改仅供单测加速，生产路径一律默认 200。 */
    static volatile long initialBackoffMillis = 200L;

    private static final int MAX_RETRIES = 3;
    private static final boolean DEFAULT_ENABLED =
            !"false".equalsIgnoreCase(System.getProperty(ENABLE_PROPERTY, ""));
    private static volatile boolean enabled = DEFAULT_ENABLED;

    private NetworkRetry() {
    }

    public static boolean enabled() {
        return enabled;
    }

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    /**
     * 操作结果：{@code retryable=true} 表示"结果本身可重试"（如 5xx 响应体），
     * 耗尽后仍会把该结果交给调用方按既有口径收敛；异常重试耗尽则原样抛出。
     */
    public record Outcome<T>(boolean retryable, T value) {

        public static <T> Outcome<T> done(T value) {
            return new Outcome<>(false, value);
        }

        public static <T> Outcome<T> retry(T value) {
            return new Outcome<>(true, value);
        }
    }

    /** 单次尝试操作；每次尝试都应重新构造请求（签名/时间戳/nonce 随次变化）。 */
    public interface Op<T> {
        Outcome<T> run() throws Exception;
    }

    /**
     * 按退避策略执行。
     *
     * @param channel 渠道码（日志用，不落敏感信息）
     * @param api     接口名（日志用）
     * @param op      单次尝试
     * @throws IOException 网络失败重试耗尽后原样抛出（调用方按 SYSTEM_ERROR 收敛）
     */
    public static <T> T attempt(String channel, String api, Op<T> op) throws Exception {
        if (!enabled()) {
            return op.run().value();
        }
        long backoff = initialBackoffMillis;
        for (int attempt = 1; ; attempt++) {
            try {
                Outcome<T> outcome = op.run();
                if (!outcome.retryable() || attempt > MAX_RETRIES) {
                    return outcome.value();
                }
            } catch (IOException e) {
                // 连接失败 / 读写超时：可重试；耗尽后原样抛出
                if (attempt > MAX_RETRIES) {
                    throw e;
                }
            }
            Thread.sleep(backoff);
            backoff *= 2;
        }
    }
}
