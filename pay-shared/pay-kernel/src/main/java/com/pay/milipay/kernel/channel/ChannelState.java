package com.pay.milipay.kernel.channel;

/**
 * 渠道六态（02/13 §4、02/15 §5）。判定顺序固定，兜底为 UNKNOWN。
 *
 * <p>处理中 / 未知 / 接口错误 / 系统错误 的业务动作相同：保持处理中并查单；
 * 差异只在可观测性与熔断统计。</p>
 */
public enum ChannelState {

    SUCCESS(true),
    FAILED(false),
    PROCESSING(false),
    UNKNOWN(false),
    INTERFACE_ERROR(false),
    SYSTEM_ERROR(false);

    private final boolean finalSuccess;

    ChannelState(boolean finalSuccess) {
        this.finalSuccess = finalSuccess;
    }

    public boolean finalSuccess() {
        return finalSuccess;
    }

    /** 除成功与明确失败外，一律保持处理中。 */
    public boolean keepsProcessing() {
        return this != SUCCESS && this != FAILED;
    }
}
