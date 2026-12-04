package com.pay.milipay.crypto;

import java.util.Base64;

/**
 * 环境变量 KEK：仅用于 local/dev/test。生产必须切换到 KMS 实现。
 *
 * <p>KEK 以 Base64 注入（32 字节），不落库、不入日志；缺失或长度不符直接构造失败。</p>
 */
public final class EnvKekProvider implements KekProvider {

    private final byte[] kek;
    private final String keyId;

    public EnvKekProvider(String base64Kek, String keyId) {
        if (base64Kek == null || base64Kek.isBlank()) {
            throw new CryptoException("PAY_CRYPTO_KEK is required for env kek provider");
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(base64Kek.trim());
        } catch (IllegalArgumentException e) {
            throw new CryptoException("PAY_CRYPTO_KEK must be Base64", e);
        }
        if (decoded.length != 32) {
            throw new CryptoException("PAY_CRYPTO_KEK must decode to 32 bytes");
        }
        this.kek = decoded;
        this.keyId = keyId == null || keyId.isBlank() ? "env-1" : keyId.trim();
    }

    @Override
    public byte[] kek() {
        return kek.clone();
    }

    @Override
    public String keyId() {
        return keyId;
    }
}
