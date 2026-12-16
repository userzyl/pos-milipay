package com.pay.milipay.merchant.service;

import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.merchant.repository.model.AppSecretPO;
import java.util.Optional;

public interface AppCredentialService extends AppCredentialApi {

    public Optional<AppSnapshot> find(String appId);
    public Optional<Signature> sign(String appId, String canonical);
    public boolean verify(String appId, String canonical, String signature);
    public Optional<String> currentKeyId(String appId);
    public AppSecretPO provisionSecret(String tenantId, String appId, String plaintext);
    /** 创建应用密钥并只返回末 4 位，避免 Controller 依赖仓储模型。 */
    default String provisionSecretOnce(String tenantId, String appId, String plaintext) {
        return provisionSecret(tenantId, appId, plaintext).secretTail;
    }
    /** 轮换结果：只暴露末 4 位，不含密文/明文。 */
    record SecretView(String appId, String secretId, String secretTail) {}
    /** 轮换应用密钥：旧密钥 ROTATING + 7 天过期，新密钥 ACTIVE；只返回末 4 位。 */
    public SecretView rotateSecret(String tenantId, String appId);
}
