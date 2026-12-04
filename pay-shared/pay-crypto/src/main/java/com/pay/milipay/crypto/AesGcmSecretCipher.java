package com.pay.milipay.crypto;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * AES-256-GCM 业务密钥实现（02/20 §4）。
 *
 * <p>密文格式：{@code v1.<keyId>.<base64url(iv || ciphertext || tag)>}。
 * 每租户通过 HKDF-SHA256 从 KEK 派生 32 字节 DEK，租户 ID 作为 AAD 参与认证，
 * 因此跨租户、跨 KEK、篡改密文都会解密失败。IV 每次随机 12 字节，禁止复用。</p>
 *
 * <p>KEK 只存在内存与 KMS/环境变量，不写日志；异常消息不含明文/密文。</p>
 */
public final class AesGcmSecretCipher implements SecretCipher {

    private static final String PREFIX = "v1";
    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;
    private static final byte[] HKDF_SALT = "pay-milipay-dek-v1".getBytes(StandardCharsets.UTF_8);

    private final KekProvider kekProvider;
    private final SecureRandom random = new SecureRandom();

    public AesGcmSecretCipher(KekProvider kekProvider) {
        if (kekProvider == null) {
            throw new CryptoException("kek provider is required");
        }
        this.kekProvider = kekProvider;
    }

    @Override
    public String encrypt(String tenantId, String plaintext) {
        requireTenant(tenantId);
        if (plaintext == null || plaintext.isEmpty()) {
            throw new CryptoException("plaintext must not be empty");
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, tenantKey(tenantId), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(tenantId.getBytes(StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            byte[] payload = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, payload, 0, iv.length);
            System.arraycopy(encrypted, 0, payload, iv.length, encrypted.length);
            return PREFIX + "." + kekProvider.keyId() + "."
                    + Base64.getUrlEncoder().withoutPadding().encodeToString(payload);
        } catch (CryptoException e) {
            throw e;
        } catch (Exception e) {
            throw new CryptoException("encrypt failed", e);
        }
    }

    @Override
    public String decrypt(String tenantId, String ciphertext) {
        requireTenant(tenantId);
        if (ciphertext == null) {
            throw new CryptoException("ciphertext is required");
        }
        String[] parts = ciphertext.split("\\.", 3);
        if (parts.length != 3 || !PREFIX.equals(parts[0])) {
            throw new CryptoException("unsupported ciphertext format");
        }
        if (!kekProvider.keyId().equals(parts[1])) {
            // KEK 轮换后旧密文需重加密；不允许在未知 KEK 上猜测解密
            throw new CryptoException("ciphertext key id does not match current KEK");
        }
        byte[] payload;
        try {
            payload = Base64.getUrlDecoder().decode(parts[2]);
        } catch (IllegalArgumentException e) {
            throw new CryptoException("ciphertext is not valid base64url", e);
        }
        if (payload.length <= IV_LENGTH) {
            throw new CryptoException("ciphertext is truncated");
        }
        try {
            byte[] iv = new byte[IV_LENGTH];
            System.arraycopy(payload, 0, iv, 0, IV_LENGTH);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, tenantKey(tenantId), new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(tenantId.getBytes(StandardCharsets.UTF_8));
            byte[] plain = cipher.doFinal(payload, IV_LENGTH, payload.length - IV_LENGTH);
            return new String(plain, StandardCharsets.UTF_8);
        } catch (CryptoException e) {
            throw e;
        } catch (Exception e) {
            // GCM 认证失败统一返回，不区分“密文坏”与“密钥错”，避免成为探测口
            throw new CryptoException("decrypt failed: authentication error", e);
        }
    }

    @Override
    public String keyId() {
        return kekProvider.keyId();
    }

    /** HKDF-SHA256 派生租户 DEK（Extract 用固定 salt，Expand info 绑定用途与租户）。 */
    private SecretKeySpec tenantKey(String tenantId) throws Exception {
        byte[] ikm = kekProvider.kek();
        byte[] prk = hmac(HKDF_SALT, ikm);
        byte[] info = concat("milipay:dek:v1:".getBytes(StandardCharsets.UTF_8),
                tenantId.getBytes(StandardCharsets.UTF_8));
        byte[] okm = hmac(prk, concat(info, new byte[]{1}));
        byte[] key = new byte[32];
        System.arraycopy(okm, 0, key, 0, 32);
        return new SecretKeySpec(key, "AES");
    }

    private static byte[] hmac(byte[] key, byte[] data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw new CryptoException("tenantId is required");
        }
    }
}
