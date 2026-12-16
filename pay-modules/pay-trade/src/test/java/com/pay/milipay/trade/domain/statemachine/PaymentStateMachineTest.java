package com.pay.milipay.trade.domain.statemachine;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.kernel.state.TransitionDecision;
import org.junit.jupiter.api.Test;

class PaymentStateMachineTest {
    @Test
    void payment_happy_path_and_refund_overlay() {
        assertThat(PaymentStateMachine.apply(PaymentState.INIT, PaymentEvent.SUBMIT).nextState()).isEqualTo("PAYING");
        assertThat(PaymentStateMachine.apply(PaymentState.PAYING, PaymentEvent.CHANNEL_SUCCESS).nextState()).isEqualTo("SUCCESS");
        assertThat(PaymentStateMachine.apply(PaymentState.SUCCESS, PaymentEvent.REFUND_PARTIAL).nextState()).isEqualTo("PARTIAL_REFUNDED");
        assertThat(PaymentStateMachine.apply(PaymentState.PARTIAL_REFUNDED, PaymentEvent.REFUND_FULL).nextState()).isEqualTo("REFUNDED");
    }

    @Test
    void payment_unknown_response_keeps_processing_and_illegal_transition_is_denied() {
        TransitionDecision denied = PaymentStateMachine.apply(PaymentState.PAYING, PaymentEvent.REFUND_FULL);
        assertThat(denied.allowed()).isFalse();
        assertThat(denied.errorCode()).isEqualTo("10500002");
        assertThat(PaymentStateMachine.apply(PaymentState.SUCCESS, PaymentEvent.CHANNEL_FAIL).allowed()).isFalse();
    }

    @Test
    void payment_terminal_states_are_irreversible() {
        assertThat(PaymentState.FAILED.terminal()).isTrue();
        assertThat(PaymentState.CLOSED.terminal()).isTrue();
        assertThat(PaymentState.REFUNDED.terminal()).isTrue();
        for (PaymentEvent event : PaymentEvent.values()) {
            assertThat(PaymentStateMachine.apply(PaymentState.FAILED, event).allowed()).isFalse();
            assertThat(PaymentStateMachine.apply(PaymentState.CLOSED, event).allowed()).isFalse();
            assertThat(PaymentStateMachine.apply(PaymentState.REFUNDED, event).allowed()).isFalse();
        }
    }

    @Test
    void target_transition_allows_implicit_submit_and_rejects_terminal_regression() {
        assertThat(PaymentStateMachine.transitionTo(PaymentState.INIT, "SUCCESS").nextState())
                .isEqualTo("SUCCESS");
        assertThat(PaymentStateMachine.transitionTo(PaymentState.INIT, "FAILED").nextState())
                .isEqualTo("FAILED");
        assertThat(PaymentStateMachine.transitionTo(PaymentState.SUCCESS, "FAILED").allowed())
                .isFalse();
        assertThat(PaymentStateMachine.transitionTo(PaymentState.CLOSED, "SUCCESS").allowed())
                .isFalse();
        assertThat(PaymentStateMachine.transitionTo(PaymentState.SUCCESS, "PARTIAL_REFUNDED").nextState())
                .isEqualTo("PARTIAL_REFUNDED");
    }
}
