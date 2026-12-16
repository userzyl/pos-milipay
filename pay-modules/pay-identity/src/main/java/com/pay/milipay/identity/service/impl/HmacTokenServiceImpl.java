package com.pay.milipay.identity.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.common.error.ErrorCode;
import com.pay.milipay.contracts.identity.TenantLeaseStore;
import com.pay.milipay.isolation.security.TokenClaims;
import com.pay.milipay.isolation.security.TokenResult;
import com.pay.milipay.identity.service.TokenService;
import com.pay.milipay.isolation.security.TokenVerifier;
import com.pay.milipay.contracts.identity.TokenVersionStore;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * HMAC-SHA256 紧凑令牌。校验顺序固定（02/06 §3.3）：
 * 签名 → 过期 → 版本号 → 租户租约 → 角色 → 数据域。任一步失败即拒绝，不降级。
 *
 * <p>生产必须通过环境变量注入 `PAY_TOKEN_SECRET`；默认值仅用于 local/test。</p>
 */
@Service
public class HmacTokenServiceImpl implements TokenService, TokenVerifier {

    private static final String HEADER = "v1";
    private static final String HMAC_ALG = "HmacSHA256";
    private static final String DEV_SECRET = "local-dev-only-change-me";

    private final ObjectMapper objectMapper;
    private final TokenVersionStore versionStore;
    private final TenantLeaseStore leaseStore;
    private final byte[] secret;
    private final String rawSecret;

    @Value("${spring.profiles.active:}")
    private String activeProfiles;

    public HmacTokenServiceImpl(ObjectMapper objectMapper,
                            TokenVersionStore versionStore,
                            TenantLeaseStore leaseStore,
                            @Value("${pay.security.token-secret:local-dev-only-change-me}") String secret) {
        this.objectMapper = objectMapper;
        this.versionStore = versionStore;
        this.leaseStore = leaseStore;
        this.rawSecret = secret;
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 生产/预发不得使用仓库缺省密钥。local/dev/test/ci 以及未显式设置 profile 的测试上下文允许缺省；
     * 其他 profile 若仍使用 DEV_SECRET，直接启动失败（fail-fast，而不是带病运行）。
     */
    @PostConstruct
    void validateSecret() {
        String profiles = activeProfiles == null ? "" : activeProfiles.toLowerCase(Locale.ROOT);
        // 空 profile 不再视为 local：未显式声明 local/dev/test/ci 时必须使用外部密钥。
        boolean local = false;
        for (String p : profiles.split(",")) {
            String name = p.trim();
            if (name.equals("local") || name.equals("dev") || name.equals("test")
                    || name.equals("ci")) {
                local = true;
            }
        }
        if (!local && DEV_SECRET.equals(rawSecret)) {
            throw new IllegalStateException(
                    "pay.security.token-secret 未配置；生产/预发禁止使用仓库缺省密钥");
        }
    }

    /**
     * 签发紧凑令牌。只签名声明，不加密；令牌必须只经 HttpOnly Cookie/Bearer 传递，禁止 localStorage。
     */
    public String issue(TokenClaims claims) {
        try {
            byte[] payload = objectMapper.writeValueAsBytes(claims);
            String payloadPart = Base64.getUrlEncoder().withoutPadding().encodeToString(payload);
            String signingInput = HEADER + "." + payloadPart;
            String signature = Base64.getUrlEncoder().withoutPadding().encodeToString(hmac(signingInput));
            return signingInput + "." + signature;
        } catch (Exception e) {
            throw new IllegalStateException("cannot issue token", e);
        }
    }

    /**
     * 六步校验顺序固定（签名→过期→版本→租约→角色→数据域）。任一步失败即拒绝，不降级；
     * 签名用常量时间比较，避免时序侧信道。
     */
    public TokenResult validate(String token) {
        if (token == null || token.isBlank()) {
            return TokenResult.fail(CommonErrorCode.AUTH_DECLARATION_MISSING);
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3 || !HEADER.equals(parts[0])) {
            return TokenResult.fail(CommonErrorCode.AUTH_INVALID);
        }
        // 1) 签名
        byte[] provided;
        try {
            provided = Base64.getUrlDecoder().decode(parts[2]);
        } catch (IllegalArgumentException e) {
            return TokenResult.fail(CommonErrorCode.AUTH_INVALID);
        }
        if (!MessageDigest.isEqual(hmac(parts[0] + "." + parts[1]), provided)) {
            return TokenResult.fail(CommonErrorCode.AUTH_INVALID);
        }
        TokenClaims claims;
        try {
            claims = objectMapper.readValue(Base64.getUrlDecoder().decode(parts[1]), TokenClaims.class);
        } catch (Exception e) {
            return TokenResult.fail(CommonErrorCode.AUTH_INVALID);
        }
        // 2) 过期
        if (claims.expired(Instant.now())) {
            return TokenResult.fail(CommonErrorCode.AUTH_INVALID);
        }
        // 3) 版本号
        if (claims.version() != versionStore.currentVersion(claims.accountId())) {
            return TokenResult.fail(CommonErrorCode.AUTH_INVALID);
        }
        // 4) 租户租约
        if (!leaseStore.active(claims.tenantId())) {
            return TokenResult.fail(CommonErrorCode.TENANT_SUSPENDED);
        }
        // 5) 角色 / 6) 数据域
        if (!claims.structurallyComplete()) {
            return TokenResult.fail(CommonErrorCode.AUTH_DECLARATION_MISSING);
        }
        return TokenResult.ok(claims);
    }

    private byte[] hmac(String input) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALG);
            mac.init(new SecretKeySpec(secret, HMAC_ALG));
            return mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("hmac failure", e);
        }
    }

    public ErrorCode invalidCode() {
        return CommonErrorCode.AUTH_INVALID;
    }
}
