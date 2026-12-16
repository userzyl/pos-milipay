package com.pay.milipay.trade.service;

import java.util.function.Supplier;

/**
 * 回调元数据上下文（§15.6.1 回调记录接线）。
 *
 * <p>回调入口在调用 {@link TradeCallbackService#apply} 前绑定通知号、渠道单号、号源、
 * 金额、耗时与入口 IP；服务实现写入 callback_record 后清理。用 ThreadLocal 是为了不改变
 * 既有服务接口签名（旧调用与单测保持兼容），且回调处理本身是同步链路。</p>
 */
public final class CallbackMetaContext {

    /** 一次回调处理的元数据；字段允许为空，缺失时不伪造。 */
    public record Meta(String notifyId, String channelTradeNo, String sourceNo,
                       String outTradeNo, Long amount, Integer costMs, String clientIp) {
        public static Meta empty() {
            return new Meta(null, null, null, null, null, null, null);
        }
    }

    private static final ThreadLocal<Meta> HOLDER = new ThreadLocal<>();

    private CallbackMetaContext() {
    }

    public static Meta current() {
        return HOLDER.get();
    }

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
}
