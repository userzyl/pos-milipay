package com.pay.milipay.boot.config;

import com.pay.milipay.crypto.AesGcmSecretCipher;
import com.pay.milipay.crypto.EnvKekProvider;
import com.pay.milipay.crypto.KekProvider;
import com.pay.milipay.crypto.KmsKekProvider;
import com.pay.milipay.crypto.SecretCipher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 业务密钥服务装配（P2-06 D1）。
 *
 * <p>local/dev/test 使用环境变量 KEK；生产配置 `pay.crypto.provider=kms` 会显式失败，
 * 因为 **生产 KMS 尚未接入**，不允许静默回退到开发密钥。KEK 不写配置仓库、不打印。</p>
 */
@Configuration
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class CryptoConfig {

    @Bean
    public SecretCipher secretCipher(
            @Value("${pay.crypto.provider:env}") String provider,
            @Value("${pay.crypto.kek:}") String base64Kek,
            @Value("${pay.crypto.key-id:env-1}") String keyId) {
        KekProvider kekProvider;
        if ("kms".equalsIgnoreCase(provider)) {
            // 生产 KMS 未接：构造即抛错，保证部署时明确失败
            kekProvider = new KmsKekProvider();
        } else {
            kekProvider = new EnvKekProvider(base64Kek, keyId);
        }
        return new AesGcmSecretCipher(kekProvider);
    }
}
