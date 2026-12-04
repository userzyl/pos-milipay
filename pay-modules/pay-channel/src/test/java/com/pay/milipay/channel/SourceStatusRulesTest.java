package com.pay.milipay.channel;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.channel.service.SourceStatusRules;
import org.junit.jupiter.api.Test;

class SourceStatusRulesTest {

    @Test
    void legal_transitions_are_allowed() {
        assertThat(SourceStatusRules.canTransition("NOT_EFFECTIVE", "EFFECTIVE")).isTrue();
        assertThat(SourceStatusRules.canTransition("EFFECTIVE", "WARNING")).isTrue();
        assertThat(SourceStatusRules.canTransition("WARNING", "SUSPENDED")).isTrue();
        assertThat(SourceStatusRules.canTransition("SUSPENDED", "EFFECTIVE")).isTrue();
        assertThat(SourceStatusRules.canTransition("OFFLINE", "EFFECTIVE")).isTrue();
    }

    @Test
    void terminal_and_illegal_transitions_are_denied() {
        assertThat(SourceStatusRules.canTransition("NOT_EFFECTIVE", "WARNING")).isFalse();
        assertThat(SourceStatusRules.canTransition("SUSPENDED", "WARNING")).isFalse();
        assertThat(SourceStatusRules.canTransition("OFFLINE", "WARNING")).isFalse();
        assertThat(SourceStatusRules.canTransition(null, "EFFECTIVE")).isFalse();
    }
}
