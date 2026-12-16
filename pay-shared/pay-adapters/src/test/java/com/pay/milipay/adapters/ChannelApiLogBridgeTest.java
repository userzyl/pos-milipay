package com.pay.milipay.adapters;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.pay.milipay.adapters.spi.ChannelApiLogBridge;
import com.pay.milipay.adapters.spi.ChannelApiLogSink;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * S09 / §15.6：渠道交互日志桥——未注册静默跳过、写失败降级不阻断、注册/注销生效。
 */
class ChannelApiLogBridgeTest {

    @AfterEach
    void tearDown() {
        ChannelApiLogBridge.unregister(ChannelApiLogBridge.get());
    }

    @Test
    void post_is_silent_when_sink_not_registered() {
        ChannelApiLogBridge.unregister(ChannelApiLogBridge.get());
        // 未注册（单测/治理域未启用）：静默跳过，行为与既有完全一致
        assertThatCode(() -> ChannelApiLogBridge.post("WXPAY", "PAY/JSAPI", 10, true,
                "PROCESSING", "P1", null)).doesNotThrowAnyException();
        assertThat(ChannelApiLogBridge.get()).isNull();
    }

    @Test
    void post_delivers_to_registered_sink_and_survives_sink_failure() {
        java.util.List<String> delivered = new java.util.ArrayList<>();
        ChannelApiLogBridge.register((channelCode, api, costMs, success, resultCode, refNo,
                                      snapshotJson) -> {
            if (api.startsWith("BOOM")) {
                throw new IllegalStateException("sink down");
            }
            delivered.add(channelCode + "/" + api + "/" + refNo);
        });

        ChannelApiLogBridge.post("WXPAY", "QUERY", 5, true, "SUCCESS", "P1", null);
        assertThat(delivered).containsExactly("WXPAY/QUERY/P1");

        // 写出端抛异常 → 桥吞掉并留 WARN，绝不阻断支付主链路
        assertThatCode(() -> ChannelApiLogBridge.post("WXPAY", "BOOM", 5, false, "X", "P1", null))
                .doesNotThrowAnyException();

        ChannelApiLogBridge.unregister(ChannelApiLogBridge.get());
        assertThat(ChannelApiLogBridge.get()).isNull();
    }
}
