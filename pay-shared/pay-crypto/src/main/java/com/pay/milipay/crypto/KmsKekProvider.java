package com.pay.milipay.crypto;

/**
 * 生产 KMS 占位实现。
 *
 * <p><b>生产 KMS 尚未接入</b>：本类只保证配置误用时快速失败，不提供任何本地密钥回退。
 * 接入 KMS（阿里云 KMS / 火山 KMS 等）后替换本类，并保留相同 keyId/KEK 语义。</p>
 */
public final class KmsKekProvider implements KekProvider {

    public KmsKekProvider() {
        throw new CryptoException("production KMS is not configured; use env provider only for local/dev/test");
    }

    @Override
    public byte[] kek() {
        throw new CryptoException("production KMS is not configured");
    }

    @Override
    public String keyId() {
        throw new CryptoException("production KMS is not configured");
    }
}
