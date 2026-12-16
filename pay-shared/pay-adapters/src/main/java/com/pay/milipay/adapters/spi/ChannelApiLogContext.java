package com.pay.milipay.adapters.spi;

import java.util.function.Supplier;

/**
 * 渠道调用资金上下文（§15.6.1 / §15.6.2 接线批）。
 *
 * <p>适配器只负责出站调用，不认识支付单/退款单；但渠道交互日志必须能按业务单号、
 * 租户、金额、触发方检索。业务层在调用适配器前用 {@link #run(Meta, Supplier)} 绑定
 * 本次调用的资金上下文，适配器出口的 {@link ChannelApiLogBridge#post} 读取后随日志落库。</p>
 *
 * <p><b>约束</b>：只在同步调用线程内生效，调用结束必须清理（{@link #run} 的 finally 保证）；
 * 上下文缺失时日志仍写，只是资金字段为空，绝不阻断支付主链路。</p>
 */
public final class ChannelApiLogContext {

    /** 一次渠道调用的资金上下文；字段允许为空（如查单没有退款单号）。 */
    public record Meta(String tenantId, String mchNo, String spNo, String outTradeNo,
                       String refundNo, String settleNo, String sourceNo, Long amount,
                       String triggerType) {
    }

    private static final ThreadLocal<Meta> HOLDER = new ThreadLocal<>();

    private ChannelApiLogContext() {
    }

    /** 当前线程上下文；未绑定时返回 null。 */
    public static Meta current() {
        return HOLDER.get();
    }

    /** 绑定上下文执行，结束后恢复原值（支持嵌套调用）。 */
    public static <T> T run(Meta meta, Supplier<T> action) {
        Meta previous = HOLDER.get();
        HOLDER.set(meta);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                HOLDER.remove();
            } else {
                HOLDER.set(previous);
            }
        }
    }

    /** void 版本。 */
    public static void run(Meta meta, Runnable action) {
        run(meta, () -> {
            action.run();
            return null;
        });
    }
}
