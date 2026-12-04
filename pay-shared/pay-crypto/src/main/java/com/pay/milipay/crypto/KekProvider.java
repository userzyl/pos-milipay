package com.pay.milipay.crypto;

/**
 * KEK 提供者。开发/测试用环境变量，生产应接 KMS；生产未接时必须显式失败，
 * 不得静默回退到开发密钥。
 */
public interface KekProvider {

    /** 32 字节 KEK。 */
    byte[] kek();

    /** 当前 KEK 标识（非秘密），进入密文头。 */
    String keyId();
}
