package com.pay.milipay.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** F12：RFC 6238 测试向量与重放保护。 */
class TotpVerifierTest {

    /** RFC 6238 附录 B 的种子 "12345678901234567890" 的 Base32。 */
    private static final String SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    @Test
    void matchesRfc6238VectorAtT59() {
        // RFC 6238：T=59s 时 8 位码 94287082，截取低 6 位为 287082。
        assertThat(TotpVerifier.codeAt(SECRET, 59)).isEqualTo("287082");
        assertThat(TotpVerifier.verify(SECRET, "287082", 59)).isTrue();
        assertThat(TotpVerifier.verify(SECRET, "000000", 59)).isFalse();
    }

    @Test
    void acceptsPreviousAndNextWindow() {
        String previous = TotpVerifier.codeAt(SECRET, 29);
        String next = TotpVerifier.codeAt(SECRET, 89);
        assertThat(TotpVerifier.verify(SECRET, previous, 59)).isTrue();
        assertThat(TotpVerifier.verify(SECRET, next, 59)).isTrue();
    }

    @Test
    void sameCodeIsAcceptedOnlyOnce() {
        String code = TotpVerifier.codeAt(SECRET, 59);
        assertThat(TotpVerifier.verifyOnce("user-replay", SECRET, code, 59)).isTrue();
        assertThat(TotpVerifier.verifyOnce("user-replay", SECRET, code, 59)).isFalse();
    }

    @Test
    void invalidSecretOrCodeFailsClosed() {
        assertThat(TotpVerifier.verify("not-base32-!!", "123456", 59)).isFalse();
        assertThat(TotpVerifier.verify(SECRET, "abcdef", 59)).isFalse();
        assertThat(TotpVerifier.verify(SECRET, null, 59)).isFalse();
    }
}
