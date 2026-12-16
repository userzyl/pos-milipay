package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.risk.SanctionsScreeningApi;
import com.pay.milipay.crypto.SecretCipher;
import com.pay.milipay.merchant.repository.BeneficialOwnerRepository;
import com.pay.milipay.merchant.repository.KycRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.MerchantRiskAssessmentRepository;
import com.pay.milipay.merchant.repository.model.BeneficialOwnerPO;
import com.pay.milipay.merchant.repository.model.KycPO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.MerchantRiskAssessmentPO;
import com.pay.milipay.merchant.service.impl.KycServiceImpl;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class KycServiceTest {

    private final KycRepository kycMapper = mock(KycRepository.class);
    private final BeneficialOwnerRepository ownerMapper = mock(BeneficialOwnerRepository.class);
    private final MerchantRiskAssessmentRepository riskMapper =
            mock(MerchantRiskAssessmentRepository.class);
    private final MchProfileRepository mchMapper = mock(MchProfileRepository.class);
    private final PlatformTransactionManager tenant = mock(PlatformTransactionManager.class);
    private final SanctionsScreeningApi screening = mock(SanctionsScreeningApi.class);
    private final SecretCipher cipher = mock(SecretCipher.class);

    private KycService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        when(tenant.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(cipher.encrypt(any(), any())).thenReturn("enc");
        ObjectProvider<SecretCipher> cipherProvider = mock(ObjectProvider.class);
        when(cipherProvider.getIfAvailable()).thenReturn(cipher);
        ObjectProvider<SanctionsScreeningApi> screeningProvider = mock(ObjectProvider.class);
        when(screeningProvider.getIfAvailable()).thenReturn(screening);
        service = new KycServiceImpl(kycMapper, ownerMapper, riskMapper, mchMapper,
                cipherProvider, screeningProvider, new ObjectMapper(), tenant);
    }

    @Test
    void submit_screens_owners_and_creates_current_assessment() {
        when(mchMapper.selectOne(any())).thenReturn(mch());
        when(screening.screen(any())).thenReturn(new SanctionsScreeningApi.Result(
                SanctionsScreeningApi.Status.CLEAR, List.of(), "SCR1"));

        KycService.KycView view = service.submit(new KycService.SubmitCommand(
                "T1", "M1", "SP1", "主体公司", "USCC", "91310000ABCDEF",
                "张三", "13800001234",
                List.of(new KycService.OwnerInput("李四", "ID_CARD", "310101199001011234",
                        "CN", 3000, true)), "U1"));

        assertThat(view.status()).isEqualTo("SUBMITTED");
        assertThat(view.screeningStatus()).isEqualTo("CLEAR");
        assertThat(view.legalIdTail()).isEqualTo("CDEF");
        assertThat(view.risk().riskLevel()).isEqualTo("L1");
        ArgumentCaptor<KycPO> kyc = ArgumentCaptor.forClass(KycPO.class);
        verify(kycMapper).insert(kyc.capture());
        assertThat(kyc.getValue().legalIdCipher).isEqualTo("enc");
        ArgumentCaptor<BeneficialOwnerPO> owner = ArgumentCaptor.forClass(BeneficialOwnerPO.class);
        verify(ownerMapper).insert(owner.capture());
        assertThat(owner.getValue().ownershipBp).isEqualTo(3000);
        assertThat(owner.getValue().controller).isEqualTo(1);
        ArgumentCaptor<MerchantRiskAssessmentPO> risk =
                ArgumentCaptor.forClass(MerchantRiskAssessmentPO.class);
        verify(riskMapper).insert(risk.capture());
        assertThat(risk.getValue().nextReviewAt).isNotNull();
    }

    @Test
    void submit_requires_identified_beneficial_owner() {
        when(mchMapper.selectOne(any())).thenReturn(mch());

        assertThatThrownBy(() -> service.submit(new KycService.SubmitCommand(
                "T1", "M1", "SP1", "主体公司", "USCC", "91310000ABCDEF",
                null, null,
                List.of(new KycService.OwnerInput("李四", "ID_CARD", "310101199001011234",
                        "CN", 1000, false)), "U1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("25%");
    }

    @Test
    void hit_screening_blocks_approval() {
        KycPO kyc = new KycPO();
        kyc.id = 1L;
        kyc.tenantId = "T1";
        kyc.mchNo = "M1";
        kyc.kycNo = "K1";
        kyc.status = "SUBMITTED";
        kyc.screeningStatus = "HIT";
        when(kycMapper.selectOne(any())).thenReturn(kyc);

        assertThatThrownBy(() -> service.approve("T1", "M1", "U1", "ok"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("筛查");
    }

    @Test
    void require_approved_rejects_missing_or_pending_kyc() {
        when(kycMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.requireApproved("T1", "M1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("KYC 未通过");
    }

    @Test
    void mark_reviews_due_updates_expired_approved_records() {
        KycPO kyc = new KycPO();
        kyc.id = 1L;
        kyc.tenantId = "T1";
        kyc.mchNo = "M1";
        kyc.status = "APPROVED";
        when(kycMapper.selectList(any())).thenReturn(List.of(kyc));

        int due = service.markReviewsDue(java.time.LocalDateTime.now());

        assertThat(due).isEqualTo(1);
        assertThat(kyc.status).isEqualTo("REVIEW_DUE");
    }

    private MchProfilePO mch() {
        MchProfilePO po = new MchProfilePO();
        po.tenantId = "T1";
        po.mchNo = "M1";
        po.spNo = "SP1";
        po.entryMode = "INDIRECT";
        po.categoryCode = "5411";
        po.status = "APPLYING";
        return po;
    }
}
