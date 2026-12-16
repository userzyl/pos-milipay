package com.pay.milipay.channel.domain.policy;

import com.pay.milipay.channel.*;
import com.pay.milipay.channel.service.*;
import com.pay.milipay.channel.repository.*;
import com.pay.milipay.channel.repository.model.*;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.channel.domain.policy.SourceStatusRules;
import org.junit.jupiter.api.Test;

class SourceStatusRulesTest {

    @Test
    void legal_transitions_are_allowed() {
        assertThat(SourceStatusRules.canTransition("NOT_EFFECTIVE", "EFFECTIVE")).isTrue();
        assertThat(SourceStatusRules.canTransition("EFFECTIVE", "WARNING")).isTrue();
        assertThat(SourceStatusRules.canTransition("WARNING", "SUSPENDED")).isTrue();
        assertThat(SourceStatusRules.canTransition("SUSPENDED", "EFFECTIVE")).isTrue();
        assertThat(SourceStatusRules.canTransition("SUSPENDED", "OFFLINE")).isTrue();
    }

    @Test
    void offline_is_terminal_and_cross_level_transitions_are_denied() {
        assertThat(SourceStatusRules.canTransition("OFFLINE", "EFFECTIVE")).isFalse();
        assertThat(SourceStatusRules.canTransition("OFFLINE", "NOT_EFFECTIVE")).isFalse();
        assertThat(SourceStatusRules.canTransition("NOT_EFFECTIVE", "SUSPENDED")).isFalse();
        assertThat(SourceStatusRules.canTransition("NOT_EFFECTIVE", "OFFLINE")).isFalse();
        assertThat(SourceStatusRules.canTransition("EFFECTIVE", "OFFLINE")).isFalse();
        assertThat(SourceStatusRules.canTransition("WARNING", "OFFLINE")).isFalse();
        assertThat(SourceStatusRules.canTransition("WARNING", "NOT_EFFECTIVE")).isFalse();
    }

    @Test
    void terminal_and_illegal_transitions_are_denied() {
        assertThat(SourceStatusRules.canTransition("NOT_EFFECTIVE", "WARNING")).isFalse();
        assertThat(SourceStatusRules.canTransition("SUSPENDED", "WARNING")).isFalse();
        assertThat(SourceStatusRules.canTransition("OFFLINE", "WARNING")).isFalse();
        assertThat(SourceStatusRules.canTransition(null, "EFFECTIVE")).isFalse();
    }
}
