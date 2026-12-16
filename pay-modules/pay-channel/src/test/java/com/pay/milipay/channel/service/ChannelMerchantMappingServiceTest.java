package com.pay.milipay.channel.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.channel.repository.ChannelMerchantMappingRepository;
import com.pay.milipay.channel.repository.SourceRepository;
import com.pay.milipay.channel.repository.model.ChannelMerchantMappingPO;
import com.pay.milipay.channel.repository.model.SourcePO;
import com.pay.milipay.channel.service.impl.ChannelMerchantMappingServiceImpl;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.crypto.SecretCipher;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** P-D1：子商户号映射台账的建档校验、盲索引与状态失效。 */
class ChannelMerchantMappingServiceTest {

    private static final class FakeCipher implements SecretCipher {
        @Override
        public String encrypt(String tenantId, String plaintext) {
            return "enc(" + tenantId + ":" + plaintext + ")";
        }

        @Override
        public String decrypt(String tenantId, String ciphertext) {
            String prefix = "enc(" + tenantId + ":";
            return ciphertext.substring(prefix.length(), ciphertext.length() - 1);
        }

        @Override
        public String keyId() {
            return "test";
        }
    }

    private ChannelMerchantMappingRepository repository;
    private SourceRepository sourceRepository;
    private ChannelMerchantMappingService service;

    @BeforeEach
    void setUp() {
        repository = mock(ChannelMerchantMappingRepository.class);
        sourceRepository = mock(SourceRepository.class);
        service = new ChannelMerchantMappingServiceImpl(repository, sourceRepository,
                new FakeCipher(), "test-hash-key");
        SourcePO source = new SourcePO();
        source.sourceNo = "S1";
        source.channelCode = "WXPAY";
        source.ownerTenantId = "SP1";
        when(sourceRepository.selectBySourceNo("S1")).thenReturn(source);
    }

    private ChannelMerchantMappingService.RegisterCommand command(String tenantId, String mchNo,
                                                                   String subMchId) {
        return new ChannelMerchantMappingService.RegisterCommand(tenantId, mchNo, "SP1", "WXPAY",
                "S1", subMchId, "sub-app", null, "ACTIVE", Set.of("JSAPI"), null, null, "op1");
    }

    @Test
    void registerStoresEncryptedIdAndBlindIndex() {
        when(repository.selectByHash(any(), any())).thenReturn(null);
        when(repository.selectActive(any(), any(), any(), any())).thenReturn(null);
        when(repository.insert(any())).thenReturn(1);

        ChannelMerchantMappingApiSnapshot snapshot = ChannelMerchantMappingApiSnapshot.of(
                service.register(command("M1", "M1", "1900000109")));

        assertThat(snapshot.channelMerchantId()).isEqualTo("1900000109");
        assertThat(snapshot.reportStatus()).isEqualTo("ACTIVE");
        assertThat(snapshot.scenes()).contains("JSAPI");
    }

    @Test
    void sameSubMerchantIdCannotBelongToAnotherMerchant() {
        ChannelMerchantMappingPO occupied = new ChannelMerchantMappingPO();
        occupied.tenantId = "M2";
        occupied.mchNo = "M2";
        occupied.spNo = "SP9";
        occupied.sourceNo = "S9";
        occupied.channelMerchantIdCipher = "enc(M2:1900000109)";
        when(repository.selectByHash(any(), any())).thenReturn(occupied);

        assertThatThrownBy(() -> service.register(command("M1", "M1", "1900000109")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("子商户号已被占用");
    }

    @Test
    void tenantMustEqualMerchantNo() {
        assertThatThrownBy(() -> service.register(command("T1", "M1", "1900000109")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("tenant_id = mch_no");
    }

    @Test
    void expireMarksRowExpired() {
        ChannelMerchantMappingPO po = new ChannelMerchantMappingPO();
        po.id = 9L;
        po.tenantId = "M1";
        po.mchNo = "M1";
        po.channelCode = "WXPAY";
        po.sourceNo = "S1";
        po.status = "ACTIVE";
        po.channelMerchantIdCipher = "enc(M1:1900000109)";
        when(repository.selectById(9L)).thenReturn(po);
        when(repository.updateStatus(9L, "M1", "EXPIRED", null)).thenReturn(1);

        var snapshot = service.expire("M1", 9L);

        assertThat(snapshot.expireAt()).isNotNull();
        assertThat(po.status).isEqualTo("EXPIRED");
    }

    // ---- P-D3 P2：存量迁移预览按「商户租户 = 商户号」约定取分配租户，不猜租户 ----

    private void wireMigrationDeps(
            com.pay.milipay.channel.service.SourceCredentialService credentialService,
            com.pay.milipay.contracts.route.SourceAllocationQueryApi allocationApi) {
        org.springframework.test.util.ReflectionTestUtils.setField(
                service, "sourceCredentialService", credentialService);
        org.springframework.test.util.ReflectionTestUtils.setField(
                service, "sourceAllocationQueryApi", allocationApi);
    }

    private com.pay.milipay.contracts.channel.ChannelCredentialApi.CredentialSnapshot wxSnapshot() {
        return new com.pay.milipay.contracts.channel.ChannelCredentialApi.CredentialSnapshot(
                "SP1", "S1", "WXPAY", "VC0001", true, "sp1", "sub1", "spAppId", "subAppId",
                null, null, "apiv3key", "pem", null, null, null, "SERIAL1234",
                null, "PROD", null, null, null, null, null, null, null);
    }

    /** 符合约定（分配租户 = 商户号）的分配行正常进入预览草案。 */
    @Test
    void previewUsesAllocationTenantUnderConvention() {
        SourcePO source = new SourcePO();
        source.sourceNo = "S1";
        source.channelCode = "WXPAY";
        source.ownerTenantId = "SP1";
        when(sourceRepository.selectByOwnerTenant("SP1")).thenReturn(List.of(source));
        when(sourceRepository.selectOpenScenes("S1")).thenReturn(List.of("JSAPI"));
        var credentialService = mock(com.pay.milipay.channel.service.SourceCredentialService.class);
        when(credentialService.activeCredential("SP1", "S1"))
                .thenReturn(java.util.Optional.of(wxSnapshot()));
        var allocationApi = mock(com.pay.milipay.contracts.route.SourceAllocationQueryApi.class);
        when(allocationApi.activeBySource("S1")).thenReturn(List.of(
                new com.pay.milipay.contracts.route.SourceAllocationQueryApi.Allocation(
                        "M1", "S1", "M1", "JSAPI")));
        wireMigrationDeps(credentialService, allocationApi);
        when(repository.selectActive(any(), any(), any(), any())).thenReturn(null);

        var drafts = service.previewFromCredential("SP1");

        assertThat(drafts).hasSize(1);
        assertThat(drafts.get(0).status()).isEqualTo("READY");
        assertThat(drafts.get(0).tenantId()).isEqualTo("M1");
        // 台账键按 tenant_id 查询（不再以 mchNo 代 tenantId）
        verify(repository).selectActive("M1", "M1", "WXPAY", "S1");
    }

    /** 越约定（分配租户缺失或 ≠ 商户号）即跳过并 warn，不猜租户。 */
    @Test
    void previewSkipsAllocationViolatingTenantConvention() {
        SourcePO source = new SourcePO();
        source.sourceNo = "S1";
        source.channelCode = "WXPAY";
        source.ownerTenantId = "SP1";
        when(sourceRepository.selectByOwnerTenant("SP1")).thenReturn(List.of(source));
        when(sourceRepository.selectOpenScenes("S1")).thenReturn(List.of("JSAPI"));
        var credentialService = mock(com.pay.milipay.channel.service.SourceCredentialService.class);
        when(credentialService.activeCredential("SP1", "S1"))
                .thenReturn(java.util.Optional.of(wxSnapshot()));
        var allocationApi = mock(com.pay.milipay.contracts.route.SourceAllocationQueryApi.class);
        when(allocationApi.activeBySource("S1")).thenReturn(List.of(
                new com.pay.milipay.contracts.route.SourceAllocationQueryApi.Allocation(
                        "T-OTHER", "S1", "M1", "JSAPI"),
                new com.pay.milipay.contracts.route.SourceAllocationQueryApi.Allocation(
                        null, "S1", "M2", "JSAPI")));
        wireMigrationDeps(credentialService, allocationApi);

        var drafts = service.previewFromCredential("SP1");

        assertThat(drafts).hasSize(2);
        assertThat(drafts).allSatisfy(d -> {
            assertThat(d.status()).isEqualTo("NEED_MANUAL");
            assertThat(d.message()).contains("不猜租户");
        });
        verify(repository, never()).selectActive(any(), any(), any(), any());
    }

    /** 只取契约需要的字段，避免测试直接依赖可变 PO。 */
    private record ChannelMerchantMappingApiSnapshot(String channelMerchantId,
                                                     String reportStatus, Set<String> scenes) {
        static ChannelMerchantMappingApiSnapshot of(
                com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.MappingSnapshot s) {
            return new ChannelMerchantMappingApiSnapshot(s.channelMerchantId(), s.reportStatus(),
                    s.scenes());
        }
    }
}
