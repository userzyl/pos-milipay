package com.pay.milipay.access.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pay.milipay.common.toolkit.SignatureCanonicalizer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class SignatureCanonicalizerTest {

    @Test
    void hmac_matches_known_vector() {
        String sig = SignatureCanonicalizer.hmacSha256Base64("key",
                "The quick brown fox jumps over the lazy dog");

        assertThat(sig).isEqualTo("97yD9DBThCSxMpjmqm+xQ+9NWaFJRhdZl0edvC0aPNg=");
    }

    @Test
    void request_canonical_uses_fixed_order_and_lower_hex_body_hash() {
        byte[] body = "{\"amount\":1}".getBytes(StandardCharsets.UTF_8);

        String canonical = SignatureCanonicalizer.requestCanonical(
                "APP1", "2026-12-04T10:00:00+08:00", "nonce1", "post",
                "/v1/pay/unified?a=1", body);

        assertThat(canonical).isEqualTo("APP12026-12-04T10:00:00+08:00nonce1POST/v1/pay/unified?a=1"
                + SignatureCanonicalizer.sha256Hex(body));
    }

    @Test
    void tampered_body_changes_signature() {
        String secret = "s3cret";
        String base = SignatureCanonicalizer.signRequest(secret, "APP1", "t", "n", "POST",
                "/v1/pay/unified", "{\"a\":1}".getBytes(StandardCharsets.UTF_8));
        String tampered = SignatureCanonicalizer.signRequest(secret, "APP1", "t", "n", "POST",
                "/v1/pay/unified", "{\"a\":2}".getBytes(StandardCharsets.UTF_8));

        assertThat(base).isNotEqualTo(tampered);
    }

    @Test
    void signature_compare_is_null_safe() {
        assertThat(SignatureCanonicalizer.signatureEquals("a", "a")).isTrue();
        assertThat(SignatureCanonicalizer.signatureEquals("a", "b")).isFalse();
        assertThat(SignatureCanonicalizer.signatureEquals(null, "a")).isFalse();
    }

    @Test
    void timestamp_window_accepts_iso_offset_and_rejects_skew() {
        Instant now = Instant.parse("2026-12-04T02:00:00Z");

        assertThat(SignatureCanonicalizer.withinWindow("2026-12-04T10:00:00+08:00", now,
                Duration.ofMinutes(5))).isTrue();
        assertThat(SignatureCanonicalizer.withinWindow("2026-12-04T10:06:00+08:00", now,
                Duration.ofMinutes(5))).isFalse();
        assertThat(SignatureCanonicalizer.withinWindow("not-a-time", now,
                Duration.ofMinutes(5))).isFalse();
        assertThat(SignatureCanonicalizer.withinWindow(null, now, Duration.ofMinutes(5))).isFalse();
    }

    @Test
    void empty_body_hash_is_stable() {
        assertThat(SignatureCanonicalizer.sha256Hex(null))
                .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    }

    @Test
    void blank_secret_is_rejected() {
        assertThatThrownBy(() -> SignatureCanonicalizer.hmacSha256Base64(" ", "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
