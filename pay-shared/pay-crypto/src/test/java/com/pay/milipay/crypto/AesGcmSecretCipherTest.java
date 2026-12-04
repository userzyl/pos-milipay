package com.pay.milipay.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class AesGcmSecretCipherTest {

    private static final String KEK = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    private AesGcmSecretCipher cipher() {
        return new AesGcmSecretCipher(new EnvKekProvider(KEK, "env-1"));
    }

    @Test
    void encrypt_decrypt_round_trip() {
        AesGcmSecretCipher cipher = cipher();

        String encrypted = cipher.encrypt("T0001", "app-secret-value");

        assertThat(encrypted).startsWith("v1.env-1.");
        assertThat(encrypted).doesNotContain("app-secret-value");
        assertThat(cipher.decrypt("T0001", encrypted)).isEqualTo("app-secret-value");
    }

    @Test
    void same_plaintext_produces_different_ciphertext() {
        AesGcmSecretCipher cipher = cipher();

        assertThat(cipher.encrypt("T0001", "same")).isNotEqualTo(cipher.encrypt("T0001", "same"));
    }

    @Test
    void tenant_is_bound_as_aad() {
        AesGcmSecretCipher cipher = cipher();
        String encrypted = cipher.encrypt("T0001", "secret");

        assertThatThrownBy(() -> cipher.decrypt("T0002", encrypted))
                .isInstanceOf(CryptoException.class)
                .hasMessageContaining("authentication");
    }

    @Test
    void tampered_ciphertext_is_rejected() {
        AesGcmSecretCipher cipher = cipher();
        String encrypted = cipher.encrypt("T0001", "secret");
        String tampered = encrypted.substring(0, encrypted.length() - 2)
                + (encrypted.endsWith("AA") ? "BB" : "AA");

        assertThatThrownBy(() -> cipher.decrypt("T0001", tampered))
                .isInstanceOf(CryptoException.class);
    }

    @Test
    void key_id_mismatch_is_rejected() {
        AesGcmSecretCipher other = new AesGcmSecretCipher(new EnvKekProvider(KEK, "env-2"));
        String encrypted = cipher().encrypt("T0001", "secret");

        assertThatThrownBy(() -> other.decrypt("T0001", encrypted))
                .isInstanceOf(CryptoException.class)
                .hasMessageContaining("key id");
    }

    @Test
    void blank_tenant_or_plaintext_is_rejected() {
        AesGcmSecretCipher cipher = cipher();

        assertThatThrownBy(() -> cipher.encrypt(" ", "x")).isInstanceOf(CryptoException.class);
        assertThatThrownBy(() -> cipher.encrypt("T0001", "")).isInstanceOf(CryptoException.class);
    }

    @Test
    void bad_env_key_is_rejected() {
        assertThatThrownBy(() -> new EnvKekProvider("short", "k"))
                .isInstanceOf(CryptoException.class);
        assertThatThrownBy(() -> new EnvKekProvider(null, "k"))
                .isInstanceOf(CryptoException.class);
    }

    @Test
    void kms_provider_fails_explicitly() {
        assertThatThrownBy(KmsKekProvider::new)
                .isInstanceOf(CryptoException.class)
                .hasMessageContaining("KMS");
    }
}
