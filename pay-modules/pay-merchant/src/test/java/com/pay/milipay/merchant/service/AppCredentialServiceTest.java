package com.pay.milipay.merchant.service;

import com.pay.milipay.merchant.*;
import com.pay.milipay.merchant.service.*;
import com.pay.milipay.merchant.repository.*;
import com.pay.milipay.merchant.repository.model.*;

import com.pay.milipay.merchant.service.impl.AppCredentialServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.crypto.AesGcmSecretCipher;
import com.pay.milipay.crypto.EnvKekProvider;
import com.pay.milipay.contracts.merchant.AppCredentialApi.AppSnapshot;
import com.pay.milipay.contracts.merchant.AppCredentialApi.Signature;
import com.pay.milipay.merchant.repository.model.AppSecretPO;
import com.pay.milipay.merchant.repository.model.MchAppPO;
import com.pay.milipay.merchant.repository.AppSecretRepository;
import com.pay.milipay.merchant.repository.MchAppRepository;
import com.pay.milipay.merchant.service.AppCredentialService;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AppCredentialServiceTest {

    private static final String KEK = Base64.getEncoder()
            .encodeToString("0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8));

    @Mock
    private MchAppRepository appMapper;
    @Mock
    private AppSecretRepository secretMapper;

    private AesGcmSecretCipher cipher;
    private AppCredentialService service;

    @BeforeEach
    void setUp() {
        cipher = new AesGcmSecretCipher(new EnvKekProvider(KEK, "env-1"));
        service = new AppCredentialServiceImpl(appMapper, secretMapper, cipher, new ObjectMapper());
    }

    private MchAppPO app() {
        MchAppPO po = new MchAppPO();
        po.appId = "APP1";
        po.tenantId = "T0001";
        po.mchNo = "M0001";
        po.status = "ACTIVE";
        po.signType = "HMAC_SHA256";
        po.ipWhitelist = "[\"127.0.0.1\",\"10.0.0.1\"]";
        return po;
    }

    private AppSecretPO secret(String id, String plain, String status) {
        AppSecretPO po = new AppSecretPO();
        po.secretId = id;
        po.appId = "APP1";
        po.tenantId = "T0001";
        po.secretCipher = cipher.encrypt("T0001", plain);
        po.secretTail = plain.substring(plain.length() - 4);
        po.status = status;
        po.effectiveFrom = LocalDateTime.now().minusDays(1);
        return po;
    }

    @Test
    void find_returns_whitelist_from_json() {
        when(appMapper.selectList(any())).thenReturn(List.of(app()));

        Optional<AppSnapshot> snapshot = service.find("APP1");

        assertThat(snapshot).isPresent();
        assertThat(snapshot.get().ipWhitelist()).containsExactly("127.0.0.1", "10.0.0.1");
    }

    @Test
    void duplicate_app_across_tenants_is_rejected() {
        when(appMapper.selectList(any())).thenReturn(List.of(app(), app()));

        assertThat(service.find("APP1")).isEmpty();
    }

    @Test
    void sign_and_verify_round_trip_with_decrypted_secret() {
        when(secretMapper.selectList(any())).thenReturn(List.of(secret("AS1", "secret-1", "ACTIVE")));

        Signature signature = service.sign("APP1", "canonical").orElseThrow();

        assertThat(signature.keyId()).isEqualTo("AS1");
        assertThat(service.verify("APP1", "canonical", signature.value())).isTrue();
        assertThat(service.verify("APP1", "canonical", "bad")).isFalse();
    }

    @Test
    void rotation_period_accepts_any_valid_secret() {
        when(secretMapper.selectList(any())).thenReturn(List.of(
                secret("AS2", "new-secret", "ACTIVE"),
                secret("AS1", "old-secret", "ROTATING")));

        String oldSignature = hmac("old-secret", "canonical");

        assertThat(service.verify("APP1", "canonical", oldSignature)).isTrue();
        assertThat(service.sign("APP1", "canonical").orElseThrow().keyId()).isEqualTo("AS2");
    }

    @Test
    void rotateSecret_marksOldRotatingAndCreatesActiveTailOnly() {
        when(appMapper.selectOne(any())).thenReturn(app());
        AppSecretPO old = secret("AS1", "old-secret", "ACTIVE");
        when(secretMapper.selectList(any())).thenReturn(List.of(old));
        org.mockito.ArgumentCaptor<AppSecretPO> captor =
                org.mockito.ArgumentCaptor.forClass(AppSecretPO.class);

        AppCredentialService.SecretView view = service.rotateSecret("T0001", "APP1");

        org.mockito.Mockito.verify(secretMapper).insert(captor.capture());
        assertThat(old.status).isEqualTo("ROTATING");
        assertThat(old.expireAt).isNotNull();
        assertThat(captor.getValue().status).isEqualTo("ACTIVE");
        assertThat(view.secretTail()).hasSize(4);
        assertThat(view.secretTail()).isEqualTo(captor.getValue().secretTail);
    }

    @Test
    void missing_secrets_make_sign_empty() {
        when(secretMapper.selectList(any())).thenReturn(List.of());

        assertThat(service.sign("APP1", "canonical")).isEmpty();
    }

    private static String hmac(String secret, String canonical) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
