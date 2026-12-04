package com.pay.milipay.crypto;

/**
 * 业务密钥加解密（02/20 §4）。仓库内所有密文列（app_secret、渠道密钥、结算账户等）
 * 统一经本接口处理，禁止各模块自写加密。
 */
public interface SecretCipher {

    /**
     * 加密。
     *
     * @param tenantId  租户；作为 AAD 绑定，跨租户解密必须失败
     * @param plaintext 明文；空值拒绝
     * @return 带版本/密钥标识的密文串
     */
    String encrypt(String tenantId, String plaintext);

    /**
     * 解密。
     *
     * @param tenantId  租户；必须与加密时一致
     * @param ciphertext 密文串
     * @return 明文
     * @throws CryptoException 格式非法、密钥不匹配、密文被篡改、租户不一致
     */
    String decrypt(String tenantId, String ciphertext);

    /** 当前 KEK 标识，写入密文便于轮换追踪。 */
    String keyId();
}
