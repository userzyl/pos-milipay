package com.pay.milipay.reverse.domain.statemachine;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.kernel.channel.ChannelState;
import org.junit.jupiter.api.Test;

class RefundStateMachineTest {
    @Test
    void channel_state_mapping_keeps_unknown_processing() {
        // 渠道明确成功/失败才落终态；SYSTEM_ERROR/UNKNOWN/PROCESSING 一律保持处理中，由查单收敛。
        assertThat(RefundStateMachine.channelStatus(ChannelState.SUCCESS)).isEqualTo("SUCCESS");
        assertThat(RefundStateMachine.channelStatus(ChannelState.FAILED)).isEqualTo("FAILED");
        assertThat(RefundStateMachine.channelStatus(ChannelState.PROCESSING)).isEqualTo("PROCESSING");
        assertThat(RefundStateMachine.channelStatus(ChannelState.UNKNOWN)).isEqualTo("PROCESSING");
        assertThat(RefundStateMachine.channelStatus(ChannelState.SYSTEM_ERROR)).isEqualTo("PROCESSING");
    }

    @Test
    void refund_happy_path_and_terminal_guard() {
        assertThat(RefundStateMachine.apply(RefundState.APPLIED, RefundEvent.APPROVE).nextState()).isEqualTo("APPROVING");
        assertThat(RefundStateMachine.apply(RefundState.APPROVING, RefundEvent.ACCEPT).nextState()).isEqualTo("PROCESSING");
        assertThat(RefundStateMachine.apply(RefundState.PROCESSING, RefundEvent.CHANNEL_SUCCESS).nextState()).isEqualTo("SUCCESS");
        assertThat(RefundStateMachine.apply(RefundState.SUCCESS, RefundEvent.CHANNEL_FAIL).allowed()).isFalse();
        assertThat(RefundStateMachine.apply(RefundState.PROCESSING, RefundEvent.CLOSE).allowed()).isTrue();
    }
}
