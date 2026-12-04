package com.pay.milipay.kernel;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.kernel.channel.ChannelStateNormalizer;
import com.pay.milipay.kernel.channel.ChannelStateNormalizer.NormalizeInput;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ChannelStateNormalizerTest {

    private static final Set<String> OK = Set.of("SUCCESS");
    private static final Set<String> FAIL = Set.of("PAYERROR");
    private static final Set<String> PENDING = Set.of("USERPAYING");

    private NormalizeInput input(boolean verified, String code, boolean amountMatched) {
        return new NormalizeInput(false, verified, code, OK, FAIL, PENDING, amountMatched, false, false, true);
    }

    @Test
    void success_requires_amount_check() {
        assertThat(ChannelStateNormalizer.normalize(input(true, "SUCCESS", true)))
                .isEqualTo(ChannelState.SUCCESS);
        assertThat(ChannelStateNormalizer.normalize(input(true, "SUCCESS", false)))
                .isEqualTo(ChannelState.UNKNOWN);
    }

    @Test
    void explicit_failure_and_processing_are_recognized() {
        assertThat(ChannelStateNormalizer.normalize(input(true, "PAYERROR", true)))
                .isEqualTo(ChannelState.FAILED);
        assertThat(ChannelStateNormalizer.normalize(input(true, "USERPAYING", true)))
                .isEqualTo(ChannelState.PROCESSING);
    }

    @Test
    void unverified_is_interface_error() {
        assertThat(ChannelStateNormalizer.normalize(input(false, "SUCCESS", true)))
                .isEqualTo(ChannelState.INTERFACE_ERROR);
    }

    @Test
    void timeout_5xx_and_unparsable_are_unknown_never_failed() {
        assertThat(ChannelStateNormalizer.normalize(
                new NormalizeInput(false, true, null, OK, FAIL, PENDING, true, true, false, true)))
                .isEqualTo(ChannelState.UNKNOWN);
        assertThat(ChannelStateNormalizer.normalize(
                new NormalizeInput(false, true, null, OK, FAIL, PENDING, true, false, true, true)))
                .isEqualTo(ChannelState.UNKNOWN);
        assertThat(ChannelStateNormalizer.normalize(
                new NormalizeInput(false, true, "SUCCESS", OK, FAIL, PENDING, true, false, false, false)))
                .isEqualTo(ChannelState.UNKNOWN);
        assertThat(ChannelStateNormalizer.normalize(input(true, "WHATEVER", true)))
                .isEqualTo(ChannelState.UNKNOWN);
    }

    @Test
    void adapter_fault_is_system_error() {
        assertThat(ChannelStateNormalizer.normalize(
                new NormalizeInput(true, true, "SUCCESS", OK, FAIL, PENDING, true, false, false, true)))
                .isEqualTo(ChannelState.SYSTEM_ERROR);
    }

    @Test
    void all_non_final_states_keep_processing() {
        assertThat(ChannelState.PROCESSING.keepsProcessing()).isTrue();
        assertThat(ChannelState.UNKNOWN.keepsProcessing()).isTrue();
        assertThat(ChannelState.INTERFACE_ERROR.keepsProcessing()).isTrue();
        assertThat(ChannelState.SYSTEM_ERROR.keepsProcessing()).isTrue();
        assertThat(ChannelState.SUCCESS.keepsProcessing()).isFalse();
        assertThat(ChannelState.FAILED.keepsProcessing()).isFalse();
    }
}
