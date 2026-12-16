package com.pay.milipay.merchant.domain.policy;

import com.pay.milipay.merchant.*;
import com.pay.milipay.merchant.service.*;
import com.pay.milipay.merchant.repository.*;
import com.pay.milipay.merchant.repository.model.*;

import static org.assertj.core.api.Assertions.assertThat;

import com.pay.milipay.merchant.domain.policy.EntryModeResolver;
import org.junit.jupiter.api.Test;

class EntryModeResolverTest {

    @Test
    void three_consistent_inputs_win() {
        assertThat(EntryModeResolver.resolve(true, "0", "DIRECT").entryMode()).isEqualTo("DIRECT");
        assertThat(EntryModeResolver.resolve(false, "SP0001", "INDIRECT").entryMode()).isEqualTo("INDIRECT");
        assertThat(EntryModeResolver.resolve(false, null, "INDIRECT").entryMode()).isEqualTo("INDIRECT");
    }

    @Test
    void conflicts_are_rejected_without_guessing() {
        assertThat(EntryModeResolver.resolve(true, "SP0001", "INDIRECT").ok()).isFalse();
        assertThat(EntryModeResolver.resolve(false, "SP0001", "DIRECT").ok()).isFalse();
        assertThat(EntryModeResolver.resolve(true, "0", null).ok()).isFalse();
        assertThat(EntryModeResolver.resolve(true, "0", "SOMETHING").ok()).isFalse();
    }
}
