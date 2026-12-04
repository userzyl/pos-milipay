package com.pay.milipay.crypto;

/**
 * 密钥服务失败异常。消息不得包含明文、密文或 KEK。
 */
public class CryptoException extends RuntimeException {

    public CryptoException(String message) {
        super(message);
    }

    public CryptoException(String message, Throwable cause) {
        super(message, cause);
    }
}
