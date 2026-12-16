package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.repository.SourceCredentialRepository;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.model.SourceCredentialPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.service.impl.SourceCredentialServiceImpl;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.channel.ChannelCredentialApi;
import com.pay.milipay.crypto.SecretCipher;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * §4.12.2 / B-02：一号源一套凭证、按 tenant+source+version 寻址、只写不读。
 */
class SourceCredentialServiceTest {

    /** 测试用可逆"加密"：只验证分支，不验证算法强度（算法由 AesGcmSecretCipher 单测覆盖）。 */
    private static final class FakeCipher implements SecretCipher {
        @Override
        public String encrypt(String tenantId, String plaintext) {
            return "enc(" + tenantId + ":" + plaintext + ")";
        }

        @Override
        public String decrypt(String tenantId, String ciphertext) {
            String prefix = "enc(" + tenantId + ":";
            if (!ciphertext.startsWith(prefix)) {
                throw new IllegalStateException("cross-tenant decrypt");
            }
            return ciphertext.substring(prefix.length(), ciphertext.length() - 1);
        }

        @Override
        public String keyId() {
            return "test-kek";
        }
    }

    private SourceCredentialRepository repository;
    private SourceRepository sourceRepository;
    private SourceCredentialService service;

    @BeforeEach
    void setUp() {
        repository = mock(SourceCredentialRepository.class);
        sourceRepository = mock(SourceRepository.class);
        service = new SourceCredentialServiceImpl(repository, sourceRepository, new FakeCipher(), "PROD");
        SourcePO source = new SourcePO();
        source.sourceNo = "S1";
        source.ownerTenantId = "T1";
        when(sourceRepository.selectOne(any())).thenReturn(source);
    }

    private ChannelCredentialApi.RotateCommand wxCommand(String sourceNo) {
        return new ChannelCredentialApi.RotateCommand("T1", sourceNo, "WXPAY",
                "sp1", "sub1", "spAppId", "subAppId", null, null, "apiv3key",
                "-----BEGIN PRIVATE KEY-----pem", "-----BEGIN PUBLIC KEY-----pub",
                null, null, "SERIAL1234", true, LocalDateTime.now().plusYears(1),
                LocalDateTime.now(), "approver", "OP1", "轮换");
    }

    private static String testCertPem() throws Exception {
        try (java.io.InputStream in = SourceCredentialServiceTest.class
                .getResourceAsStream("/alipay-test-cert.pem")) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }

    /** F16：支付宝证书模式录入命令；certSn 由测试显式传入（可为 null 表示不校验）。 */
    private ChannelCredentialApi.RotateCommand alipayCertCommand(String appCertSn,
                                                                 boolean withRootCert)
            throws Exception {
        String cert = testCertPem();
        return new ChannelCredentialApi.RotateCommand("T1", "S1", "ALIPAY",
                null, null, null, null, "app1", null, "apiv3",
                "-----BEGIN PRIVATE KEY-----pem", "-----BEGIN PUBLIC KEY-----pub",
                appCertSn, null, null, false, LocalDateTime.now().plusYears(1),
                LocalDateTime.now(), "approver", "OP1", "证书模式", null, null,
                "PUBLIC_CERT", cert, cert, withRootCert ? cert : null);
    }

    @Test
    void alipayCertModeStoresComputedCertSnAndCerts() throws Exception {
        when(repository.selectBySource("T1", "S1")).thenReturn(List.of());
        when(repository.insert(any())).thenReturn(1);

        service.rotate(alipayCertCommand(null, true));

        org.mockito.ArgumentCaptor<SourceCredentialPO> captor =
                org.mockito.ArgumentCaptor.forClass(SourceCredentialPO.class);
        org.mockito.Mockito.verify(repository).insert(captor.capture());
        SourceCredentialPO stored = captor.getValue();
        // SN 以证书计算值为准（不采用请求体/手填值）
        assertThat(stored.appCertSnCipher).contains("f28dfe3c1b87539a83a032c72298b498");
        assertThat(stored.rootCertSnCipher).contains("f28dfe3c1b87539a83a032c72298b498");
        assertThat(stored.signMode).isEqualTo("PUBLIC_CERT");
        assertThat(stored.alipayPublicCertCipher).isNotNull();
        assertThat(stored.alipayRootCertCipher).isNotNull();
    }

    @Test
    void alipayCertModeRejectsMissingRootCert() throws Exception {
        assertThatThrownBy(() -> service.rotate(alipayCertCommand(null, false)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("证书模式必填");
    }

    @Test
    void alipayCertModeRejectsMismatchedCertSn() throws Exception {
        assertThatThrownBy(() -> service.rotate(alipayCertCommand("deadbeef", true)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("app_cert_sn");
    }

    @Test
    void rotateStoresEncryptedAndReturnsNoPlaintext() {
        when(repository.selectBySource("T1", "S1")).thenReturn(List.of());
        when(repository.insert(any())).thenReturn(1);
        ChannelCredentialApi.CredentialView view = service.rotate(wxCommand("S1"));

        assertThat(view.sourceNo()).isEqualTo("S1");
        assertThat(view.credentialVersion()).isEqualTo("VC0001");
        assertThat(view.status()).isEqualTo("PENDING");
        // 只暴露末 4 位，不返回证书序列号全文，更不返回密钥
        assertThat(view.serialNoTail()).isEqualTo("1234");
        assertThat(view.toString()).doesNotContain("pem").doesNotContain("apiv3key");
    }

    @Test
    void rotateRejectsMissingPartnerFields() {
        ChannelCredentialApi.RotateCommand missingSubMch =
                new ChannelCredentialApi.RotateCommand("T1", "S1", "WXPAY",
                        "sp1", null, "spAppId", "subAppId", null, null, "apiv3key",
                        "pem", "pub", null, null, "S1", true, null, null, "a", "OP1", null);

        assertThatThrownBy(() -> service.rotate(missingSubMch))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("sub_mchid");
    }

    @Test
    void rotateRejectsSourceOwnedByAnotherTenant() {
        SourcePO otherOwner = new SourcePO();
        otherOwner.sourceNo = "S9";
        otherOwner.ownerTenantId = "T2";
        when(sourceRepository.selectOne(any())).thenReturn(otherOwner);

        assertThatThrownBy(() -> service.rotate(wxCommand("S9")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不属于该租户");
    }

    @Test
    void partnerRequiresFullSerialNo() {
        ChannelCredentialApi.RotateCommand noSerial =
                new ChannelCredentialApi.RotateCommand("T1", "S1", "WXPAY",
                        "sp1", "sub1", "spAppId", "subAppId", null, null, "apiv3key",
                        "pem", "pub", null, null, null, true, null, null, "a", "OP1", null);

        assertThatThrownBy(() -> service.rotate(noSerial))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("完整商户API证书序列号");
    }

    @Test
    void rotateStoresAndDecryptsFullSerialNo() {
        service.rotate(wxCommand("S1"));
        org.mockito.ArgumentCaptor<SourceCredentialPO> captor =
                org.mockito.ArgumentCaptor.forClass(SourceCredentialPO.class);
        org.mockito.Mockito.verify(repository, org.mockito.Mockito.atLeastOnce())
                .insert(captor.capture());
        SourceCredentialPO stored = captor.getValue();
        stored.status = "ACTIVE";
        when(repository.selectActiveEnv("T1", "S1", "PROD")).thenReturn(stored);

        ChannelCredentialApi.CredentialSnapshot snapshot =
                service.activeCredential("T1", "S1").orElseThrow();

        // 签名头必须用完整序列号，而不是末 4 位
        assertThat(snapshot.serialNo()).isEqualTo("SERIAL1234");
    }

    @Test
    void partnerRejectsSubMchIdEqualToSpMchId() {
        ChannelCredentialApi.RotateCommand sameMch =
                new ChannelCredentialApi.RotateCommand("T1", "S1", "WXPAY",
                        "same-mch", "same-mch", "spAppId", "subAppId", null, null, "apiv3key",
                        "-----BEGIN PRIVATE KEY-----pem", "-----BEGIN PUBLIC KEY-----pub",
                        null, null, "SERIAL1234", true, LocalDateTime.now().plusYears(1),
                        LocalDateTime.now(), "approver", "OP1", "轮换");

        assertThatThrownBy(() -> service.rotate(sameMch))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("子商户号不能等于服务商商户号");
    }

    @Test
    void activeCredentialDecryptsOnlyForOwnerTenant() {
        SourceCredentialPO po = new SourceCredentialPO();
        po.tenantId = "T1";
        po.sourceNo = "S1";
        po.channelCode = "WXPAY";
        po.credentialVersion = "VC0001";
        po.status = "ACTIVE";
        po.partnerMode = 1;
        po.spMchIdCipher = "enc(T1:sp1)";
        po.subMchIdCipher = "enc(T1:sub1)";
        po.spAppIdCipher = "enc(T1:spAppId)";
        po.apiV3KeyCipher = "enc(T1:apiv3key)";
        po.privateKeyCipher = "enc(T1:pem)";
        po.serialNoTail = "1234";
        when(repository.selectActiveEnv("T1", "S1", "PROD")).thenReturn(po);

        ChannelCredentialApi.CredentialSnapshot snapshot =
                service.activeCredential("T1", "S1").orElseThrow();

        assertThat(snapshot.spMchId()).isEqualTo("sp1");
        assertThat(snapshot.subMchId()).isEqualTo("sub1");
        assertThat(snapshot.apiV3Key()).isEqualTo("apiv3key");
        assertThat(snapshot.partnerMode()).isTrue();
    }

    @Test
    void activeCredentialEmptyWhenNoActiveRow() {
        when(repository.selectActiveEnv("T1", "S1", "PROD")).thenReturn(null);
        assertThat(service.activeCredential("T1", "S1")).isEmpty();
        assertThat(service.activeCredential(null, "S1")).isEmpty();
        assertThat(service.activeCredential("T1", "  ")).isEmpty();
    }

    @Test
    void activateRetiresOthers() {
        SourceCredentialPO pending = new SourceCredentialPO();
        pending.id = 1L;
        pending.tenantId = "T1";
        pending.sourceNo = "S1";
        pending.credentialVersion = "VC0002";
        pending.status = "PENDING";
        pending.channelCode = "WXPAY";
        when(repository.selectByVersion("T1", "S1", "VC0002")).thenReturn(pending);
        when(repository.update(any(), any())).thenReturn(1);
        when(repository.retireOthers(any(), any(), any(), any())).thenReturn(1);

        ChannelCredentialApi.CredentialView view = service.activate("T1", "S1", "VC0002");
        assertThat(view.status()).isEqualTo("ACTIVE");
    }

    /** S01：切流写路径带 version 条件更新，并发修改拒绝（乐观锁）。 */
    @Test
    void activateRejectedOnVersionConflict() {
        SourceCredentialPO pending = new SourceCredentialPO();
        pending.id = 1L;
        pending.tenantId = "T1";
        pending.sourceNo = "S1";
        pending.credentialVersion = "VC0002";
        pending.status = "PENDING";
        pending.channelCode = "WXPAY";
        when(repository.selectByVersion("T1", "S1", "VC0002")).thenReturn(pending);
        when(repository.update(any(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.activate("T1", "S1", "VC0002"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("并发");
    }

    @Test
    void versionIncrementsFromExistingMax() {
        SourceCredentialPO existing = new SourceCredentialPO();
        existing.credentialVersion = "VC0007";
        when(repository.selectBySource("T1", "S1")).thenReturn(List.of(existing));
        when(repository.insert(any())).thenReturn(1);

        assertThat(service.rotate(wxCommand("S1")).credentialVersion()).isEqualTo("VC0008");
    }

    @Test
    void expireInPastIsRejected() {
        ChannelCredentialApi.RotateCommand expired =
                new ChannelCredentialApi.RotateCommand("T1", "S1", "WXPAY",
                        "sp1", "sub1", "spAppId", "subAppId", null, null, "apiv3key",
                        "pem", "pub", null, null, "S1", true,
                        LocalDateTime.now().minusDays(1), null, "a", "OP1", null);

        assertThatThrownBy(() -> service.rotate(expired))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("到期日");
    }

    @Test
    void alipayPartnerRequiresAuthToken() {
        ChannelCredentialApi.RotateCommand noToken =
                new ChannelCredentialApi.RotateCommand("T1", "S1", "ALIPAY",
                        null, null, null, null, "2026001", null, null,
                        "pem", "pub", "appCertSn", "rootCertSn", "S1", true,
                        null, null, "a", "OP1", null);

        assertThatThrownBy(() -> service.rotate(noToken))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("app_auth_token");
    }

    /** S13：V2 付款码两项凭证必须成对出现，避免只有密钥没有证书导致撤销不可用。 */
    @Test
    void wxV2CredentialsMustBeCompletePair() {
        ChannelCredentialApi.RotateCommand keyOnly = wxV2Command(
                "0123456789abcdef0123456789abcdef", null);

        assertThatThrownBy(() -> service.rotate(keyOnly))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("必须同时提供");
    }

    /** S13 / V204：APIv2 密钥固定 32 字节。 */
    @Test
    void wxV2ApiKeyMustBe32Bytes() throws Exception {
        ChannelCredentialApi.RotateCommand shortKey = wxV2Command("short-key",
                testCertPem());

        assertThatThrownBy(() -> service.rotate(shortKey))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("32 字节");
    }

    private ChannelCredentialApi.RotateCommand wxV2Command(String v2ApiKey,
                                                           String clientCertPem) {
        return new ChannelCredentialApi.RotateCommand("T1", "S1", "WXPAY",
                "sp1", "sub1", "spAppId", "subAppId", null, null, "apiv3key",
                "-----BEGIN PRIVATE KEY-----pem", "-----BEGIN PUBLIC KEY-----pub",
                null, null, "SERIAL1234", true, LocalDateTime.now().plusYears(1),
                LocalDateTime.now(), "approver", "OP1", "轮换", null, null, null,
                null, null, null, v2ApiKey, clientCertPem);
    }

    /** F16：轮换预检——加密回读不一致（如主密钥未同步）必须在写库前拒绝轮换。 */
    @Test
    void rotatePrecheckRejectsUndecryptableCredential() {
        SecretCipher broken = new SecretCipher() {
            @Override
            public String encrypt(String tenantId, String plaintext) {
                return "cipher(" + plaintext + ")";
            }

            @Override
            public String decrypt(String tenantId, String ciphertext) {
                return "damaged";
            }

            @Override
            public String keyId() {
                return "broken-kek";
            }
        };
        SourceCredentialServiceImpl brokenService = new SourceCredentialServiceImpl(
                repository, sourceRepository, broken, "PROD");
        when(repository.selectBySource("T1", "S1")).thenReturn(List.of());

        assertThatThrownBy(() -> brokenService.rotate(wxCommand("S1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("轮换预检");

        org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).insert(any());
    }
}
