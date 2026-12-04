package com.pay.milipay.merchant.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.crypto.CryptoException;
import com.pay.milipay.crypto.SecretCipher;
import com.pay.milipay.merchant.entity.AppSecretPO;
import com.pay.milipay.merchant.entity.MchAppPO;
import com.pay.milipay.merchant.mapper.AppSecretMapper;
import com.pay.milipay.merchant.mapper.MchAppMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

/**
 * 应用凭据实现（P2-06 D2）。
 *
 * <p>pay-access 通过 {@link AppCredentialApi} 读取应用与验签/签名；本类内部才解密 app_secret，
 * 明文不跨模块、不入日志。轮换期验签遍历所有仍有效密钥，签名固定用最新一把。</p>
 */
@Service
@ConditionalOnProperty(prefix = "pay.merchant", name = "enabled", havingValue = "true")
public class AppCredentialService implements AppCredentialApi {

    private static final Logger log = LoggerFactory.getLogger(AppCredentialService.class);

    private final MchAppMapper appMapper;
    private final AppSecretMapper secretMapper;
    private final SecretCipher secretCipher;
    private final ObjectMapper objectMapper;

    public AppCredentialService(MchAppMapper appMapper, AppSecretMapper secretMapper,
                                SecretCipher secretCipher, ObjectMapper objectMapper) {
        this.appMapper = appMapper;
        this.secretMapper = secretMapper;
        this.secretCipher = secretCipher;
        this.objectMapper = objectMapper;
    }

    @Override
    public Optional<AppSnapshot> find(String appId) {
        if (appId == null || appId.isBlank()) {
            return Optional.empty();
        }
        List<MchAppPO> apps = appMapper.selectList(new QueryWrapper<MchAppPO>()
                .eq("app_id", appId).orderByAsc("id").last("LIMIT 2"));
        if (apps.isEmpty()) {
            return Optional.empty();
        }
        if (apps.size() > 1) {
            // 同一 app_id 出现在多个租户时不能猜归属，宁可拒绝也不串租户
            log.warn("duplicate app_id across tenants, reject appId={}", appId);
            return Optional.empty();
        }
        MchAppPO app = apps.get(0);
        return Optional.of(new AppSnapshot(app.appId, app.tenantId, app.mchNo, app.status,
                app.signType, parseWhitelist(app.ipWhitelist)));
    }

    @Override
    public Optional<Signature> sign(String appId, String canonical) {
        Optional<AppSecretPO> current = validSecrets(appId).stream().findFirst();
        if (current.isEmpty()) {
            return Optional.empty();
        }
        AppSecretPO secret = current.get();
        try {
            String plain = secretCipher.decrypt(secret.tenantId, secret.secretCipher);
            return Optional.of(new Signature(secret.secretId, hmacBase64(plain, canonical)));
        } catch (CryptoException e) {
            log.error("app secret decrypt failed appId={} secretId={}", appId, secret.secretId);
            return Optional.empty();
        }
    }

    @Override
    public boolean verify(String appId, String canonical, String signature) {
        if (signature == null || signature.isBlank()) {
            return false;
        }
        for (AppSecretPO secret : validSecrets(appId)) {
            try {
                String plain = secretCipher.decrypt(secret.tenantId, secret.secretCipher);
                if (MessageDigest.isEqual(hmacBase64(plain, canonical).getBytes(StandardCharsets.UTF_8),
                        signature.getBytes(StandardCharsets.UTF_8))) {
                    return true;
                }
            } catch (CryptoException e) {
                // 单把密钥不可用不影响其余有效密钥；不打印密文
                log.warn("app secret unavailable appId={} secretId={}", appId, secret.secretId);
            }
        }
        return false;
    }

    @Override
    public Optional<String> currentKeyId(String appId) {
        return validSecrets(appId).stream().findFirst().map(secret -> secret.secretId);
    }

    /**
     * 生成并写入应用密钥（密文列）。这是 P2-03 密钥轮换的底层能力；
     * 对外接口仍由商户端轮换流程调用，不直接暴露明文。
     *
     * @param tenantId  租户
     * @param appId     应用
     * @param plaintext 生成时的明文，仅用于加密与末四位
     * @return 不含明文的密钥记录（secret_cipher 为密文）
     */
    public AppSecretPO provisionSecret(String tenantId, String appId, String plaintext) {
        if (tenantId == null || tenantId.isBlank() || appId == null || appId.isBlank()
                || plaintext == null || plaintext.isBlank()) {
            throw new BizException(CommonErrorCode.PARAM_MISSING);
        }
        AppSecretPO po = new AppSecretPO();
        po.secretId = "AS" + System.currentTimeMillis() + UUID.randomUUID().toString().substring(0, 4);
        po.appId = appId;
        po.tenantId = tenantId;
        po.secretCipher = secretCipher.encrypt(tenantId, plaintext);
        po.secretTail = plaintext.length() <= 4 ? plaintext : plaintext.substring(plaintext.length() - 4);
        po.status = "ACTIVE";
        po.effectiveFrom = LocalDateTime.now();
        secretMapper.insert(po);
        return po;
    }

    private List<AppSecretPO> validSecrets(String appId) {
        if (appId == null || appId.isBlank()) {
            return List.of();
        }
        LocalDateTime now = LocalDateTime.now();
        return secretMapper.selectList(new QueryWrapper<AppSecretPO>()
                .eq("app_id", appId)
                .in("status", "ACTIVE", "ROTATING")
                .le("effective_from", now)
                .and(w -> w.isNull("expire_at").or().gt("expire_at", now))
                .orderByDesc("effective_from").orderByDesc("id"));
    }

    private Set<String> parseWhitelist(String json) {
        Set<String> ips = new LinkedHashSet<>();
        if (json == null || json.isBlank()) {
            return ips;
        }
        try {
            JsonNode node = objectMapper.readTree(json);
            if (node != null && node.isArray()) {
                node.forEach(item -> {
                    if (item.isTextual() && !item.asText().isBlank()) {
                        ips.add(item.asText().trim());
                    }
                });
            }
        } catch (Exception e) {
            // 配置坏掉不能当“白名单为空即拒绝”之外的第二种解释：返回空集合继续拒绝
            log.warn("invalid ip_whitelist json appId source");
        }
        return ips;
    }

    private static String hmacBase64(String secret, String canonical) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }
}
