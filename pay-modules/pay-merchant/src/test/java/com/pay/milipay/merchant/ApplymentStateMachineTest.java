package com.pay.milipay.merchant;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.merchant.service.ApplymentStateMachine;
import org.junit.jupiter.api.Test;

class ApplymentStateMachineTest {

    @Test
    void seven_step_happy_path_and_supplement_loop() {
        assertThat(ApplymentStateMachine.canTransition("SUBMITTED", "REVIEWING")).isTrue();
        assertThat(ApplymentStateMachine.canTransition("REVIEWING", "REPORTING")).isTrue();
        assertThat(ApplymentStateMachine.canTransition("REPORTING", "SUPPLEMENT")).isTrue();
        assertThat(ApplymentStateMachine.canTransition("SUPPLEMENT", "REVIEWING")).isTrue();
        assertThat(ApplymentStateMachine.canTransition("APPROVED", "ACTIVATED")).isTrue();
    }

    @Test
    void terminal_states_and_illegal_transitions_are_denied() {
        assertThat(ApplymentStateMachine.canTransition("REJECTED", "REVIEWING")).isFalse();
        assertThat(ApplymentStateMachine.canTransition("ACTIVATED", "REJECTED")).isFalse();
        assertThat(ApplymentStateMachine.canTransition("SUBMITTED", "ACTIVATED")).isFalse();
        assertThat(ApplymentStateMachine.canTransition(null, "REVIEWING")).isFalse();
    }
}
