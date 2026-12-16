package com.pay.milipay.identity.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ViewAsStateTest {

    @Test
    void enter_exit_tracks_target_by_session() {
        ViewAsState state = new ViewAsState();
        state.enter("s1", "T0002");
        assertThat(state.active("s1")).isTrue();
        assertThat(state.target("s1")).isEqualTo("T0002");
        state.exit("s1");
        assertThat(state.active("s1")).isFalse();
        assertThat(state.active("s2")).isFalse();
    }
}
