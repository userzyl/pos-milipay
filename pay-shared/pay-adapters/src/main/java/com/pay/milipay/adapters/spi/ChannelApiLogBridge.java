package com.pay.milipay.adapters.spi;

/**
 * 渠道交互日志桥（S09 / §15.6）：adapters 与治理域日志实现之间的静态桥。
 *
 * <p>适配器实例由 {@code ChannelAdapterFactory} 按号源凭证快照构造，不是 Spring Bean，
 * 无法注入 LogWriteApi；实现方（pay-govern）在装配完成后向本桥注册写出端，
 * 适配器在出站出口调用 {@link #post}。</p>
 *
 * <p>两条硬约束：桥未注册（单测 / 治理域未启用）时静默跳过，行为与既有完全一致；
 * 写出端抛任何异常都只留 WARN 痕迹，绝不阻断支付主链路（§15.6.4 日志只增不改）。</p>
 */
public final class ChannelApiLogBridge {

    private static final System.Logger LOG = System.getLogger(ChannelApiLogBridge.class.getName());

    private static volatile ChannelApiLogSink sink;

    private ChannelApiLogBridge() {
    }

    /** 装配完成后由实现方注册；重复注册以最后一次为准。 */
    public static void register(ChannelApiLogSink sink) {
        ChannelApiLogBridge.sink = sink;
    }

    /** 实现方销毁时注销，避免向已关闭的写入端投递。 */
    public static void unregister(ChannelApiLogSink sink) {
        if (ChannelApiLogBridge.sink == sink) {
            ChannelApiLogBridge.sink = null;
        }
    }

    /** 当前写出端；未注册返回 null。 */
    public static ChannelApiLogSink get() {
        return sink;
    }

    /** 适配器出站出口统一入口：未注册跳过、异常降级，永不抛出。 */
    public static void post(String channelCode, String api, Integer costMs, boolean success,
                            String resultCode, String refNo, String snapshotJson) {
        ChannelApiLogSink target = sink;
        if (target == null) {
            return;
        }
        try {
            target.outbound(channelCode, api, costMs, success, resultCode, refNo, snapshotJson);
        } catch (RuntimeException e) {
            LOG.log(System.Logger.Level.WARNING,
                    "channel_api_log outbound write failed channel=" + channelCode
                            + " api=" + api + ": " + e.getMessage());
        }
    }
}
