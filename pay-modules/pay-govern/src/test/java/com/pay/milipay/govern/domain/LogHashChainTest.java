package com.pay.milipay.govern.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** §15.6.4 / B-07：日志哈希链——篡改必须可被发现，链起点与脱敏变更不得误判破链。 */
class LogHashChainTest {

    @Test
    void sameContentProducesSameHash() {
        String first = LogHashChain.compute(null, 1L, "u1", "T1", "TRADE", "CREATE", "P1", "{}", "2026-12-08T10:00:00");
        String second = LogHashChain.compute(null, 1L, "u1", "T1", "TRADE", "CREATE", "P1", "{}", "2026-12-08T10:00:00");

        assertThat(first).isEqualTo(second).hasSize(64);
    }

    @Test
    void changedContentProducesDifferentHash() {
        String original = LogHashChain.compute(null, 1L, "u1", "T1", "TRADE", "CREATE", "P1", "{}", "t1");
        String tampered = LogHashChain.compute(null, 1L, "u1", "T1", "TRADE", "CREATE", "P2", "{}", "t1");

        assertThat(original).isNotEqualTo(tampered);
    }

    @Test
    void differentPrevHashProducesDifferentHash() {
        String a = LogHashChain.compute(LogHashChain.GENESIS, 2L, "u1", "T1", "M", "A", "P", "{}", "t");
        String b = LogHashChain.compute("a".repeat(64), 2L, "u1", "T1", "M", "A", "P", "{}", "t");

        assertThat(a).isNotEqualTo(b);
    }

    @Test
    void verifyDetectsTampering() {
        String curr = LogHashChain.compute(null, 1L, "u1", "T1", "TRADE", "CREATE", "P1", "{}", "t");
        assertThat(LogHashChain.verify(null, curr, 1L, "u1", "T1", "TRADE", "CREATE", "P1", "{}", "t"))
                .isTrue();
        // 把目标单号改掉 → 校验失败
        assertThat(LogHashChain.verify(null, curr, 1L, "u1", "T1", "TRADE", "CREATE", "P2", "{}", "t"))
                .isFalse();
    }

    @Test
    void nullPrevHashEqualsGenesis() {
        String withNull = LogHashChain.compute(null, 1L, "u");
        String withGenesis = LogHashChain.compute(LogHashChain.GENESIS, 1L, "u");

        assertThat(withNull).isEqualTo(withGenesis);
    }

    @Test
    void nullAndEmptyPartsAreEquivalent() {
        // 避免 null 与 "" 产生不同哈希导致"换了个空值就断链"
        assertThat(LogHashChain.compute(null, 1L, null)).isEqualTo(LogHashChain.compute(null, 1L, ""));
    }

    @Test
    void verifyRejectsBlankExpectedHash() {
        assertThat(LogHashChain.verify(null, null, 1L)).isFalse();
        assertThat(LogHashChain.verify(null, "  ", 1L)).isFalse();
    }
}
