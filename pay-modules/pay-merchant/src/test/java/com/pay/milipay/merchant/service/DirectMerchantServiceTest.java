package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.model.DirectProfilePO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.service.impl.DirectMerchantServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** §7.1 / B-09 / AUD-17：直连四件事、归属哨兵 0、合单四前置、未签约返回未签约。 */
class DirectMerchantServiceTest {

    private MchProfileRepository mchRepository;
    private DirectProfileRepository directRepository;
    private DirectMerchantService service;

    @BeforeEach
    void setUp() {
        mchRepository = mock(MchProfileRepository.class);
        directRepository = mock(DirectProfileRepository.class);
        service = new DirectMerchantServiceImpl(mchRepository, directRepository);
        when(mchRepository.insert(any())).thenReturn(1);
        when(mchRepository.update(any(), any())).thenReturn(1);
        when(mchRepository.updateById(any())).thenReturn(1);
        when(directRepository.insert(any())).thenReturn(1);
        when(directRepository.updateById(any())).thenReturn(1);
        when(mchRepository.selectCount(any())).thenReturn(0L);
    }

    /** P1-3：与控制器真实链路一致——CreateRequest 不含账户字段，accountRefMasked 恒为 null。 */
    private DirectMerchantService.CreateCommand command(Boolean combine) {
        return new DirectMerchantService.CreateCommand("T1", "M1", "直连商户", "5411",
                "WXPAY", "CH_MCH_1", "AGV1", LocalDateTime.now(),
                LocalDateTime.now().plusYears(1), "T1", null, combine,
                List.of("REFUND", "SPLIT", "RECON"), "op1");
    }

    @Test
    void createSetsSentinelSpNoAndActivates() {
        DirectMerchantService.DirectView view = service.create(command(false));

        assertThat(view.status()).isEqualTo("ACTIVE");
        assertThat(view.mchNo()).isEqualTo("M1");
        // 归属哨兵：sp_no 恒为 "0"（§7.1.1 硬规则 1）
        org.mockito.ArgumentCaptor<MchProfilePO> captor =
                org.mockito.ArgumentCaptor.forClass(MchProfilePO.class);
        org.mockito.Mockito.verify(mchRepository).insert(captor.capture());
        assertThat(captor.getValue().spNo).isEqualTo("0");
        assertThat(captor.getValue().entryMode).isEqualTo("DIRECT");
    }

    @Test
    void createRequiresChannelAgreement() {
        // §7.1.1：②未完成时不许开通——签约信息缺失直接拒绝
        assertThatThrownBy(() -> service.create(new DirectMerchantService.CreateCommand(
                "T1", "M1", "直连", "5411", "WXPAY", null, null, null, null,
                "T1", null, false, List.of("REFUND"), "op1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("渠道商户号");
    }

    @Test
    void createRejectsInvalidSettleMode() {
        assertThatThrownBy(() -> service.create(new DirectMerchantService.CreateCommand(
                "T1", "M1", "直连", "5411", "WXPAY", "CH1", "AGV1", null, null,
                "T9", null, false, List.of("REFUND"), "op1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("结算周期");
    }

    @Test
    void createWithoutSettlementAccountSucceedsAndPersistsNoAccount() {
        // P1-3 / F09：创建不再要求、也不写入结算账户（accountRefMasked 为空照常创建），
        // direct_profile.account_ref_masked 必须为 null；结算账户走 apply→户名一致性→
        // 双人复核→T+1 专用流程。
        DirectMerchantService.DirectView view = service.create(command(false));

        assertThat(view.status()).isEqualTo("ACTIVE");
        assertThat(view.accountRefMasked()).isNull();
        org.mockito.ArgumentCaptor<DirectProfilePO> captor =
                org.mockito.ArgumentCaptor.forClass(DirectProfilePO.class);
        org.mockito.Mockito.verify(directRepository).insert(captor.capture());
        assertThat(captor.getValue().accountRefMasked).isNull();
    }

    @Test
    void createIgnoresManuallyPassedSettlementAccount() {
        // P1-3 反例反转：即使调用方手工传 accountRefMasked，创建也不落结算账户
        // （防止回归"手工传掩码掩盖与验真流程脱节"）。
        DirectMerchantService.DirectView view = service.create(new DirectMerchantService.CreateCommand(
                "T1", "M1", "直连商户", "5411", "WXPAY", "CH_MCH_1", "AGV1",
                LocalDateTime.now(), LocalDateTime.now().plusYears(1), "T1", "ACC****1234",
                false, List.of("REFUND", "SPLIT", "RECON"), "op1"));

        assertThat(view.accountRefMasked()).isNull();
        org.mockito.ArgumentCaptor<DirectProfilePO> captor =
                org.mockito.ArgumentCaptor.forClass(DirectProfilePO.class);
        org.mockito.Mockito.verify(directRepository).insert(captor.capture());
        assertThat(captor.getValue().accountRefMasked).isNull();
    }

    @Test
    void combineRequiresSplitAndRefund() {
        // 合单四前置：缺 SPLIT 或 REFUND 不允许开合单
        assertThatThrownBy(() -> service.create(new DirectMerchantService.CreateCommand(
                "T1", "M1", "直连", "5411", "WXPAY", "CH1", "AGV1", null, null,
                "T1", null, true, List.of("REFUND"), "op1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("合单四前置");
    }

    @Test
    void combineAllowedWhenSplitAndRefundPresent() {
        DirectMerchantService.DirectView view = service.create(command(true));
        assertThat(view.combinePayEnabled()).isTrue();
    }

    @Test
    void signedAndActiveFalseWhenApplying() {
        MchProfilePO mch = new MchProfilePO();
        mch.tenantId = "T1";
        mch.mchNo = "M1";
        mch.entryMode = "DIRECT";
        mch.status = "APPLYING";
        when(mchRepository.selectOne(any())).thenReturn(mch);

        // 未签约：返回 false，调用方据此抛"未签约"而不是"系统异常"
        assertThat(service.signedAndActive("T1", "M1")).isFalse();
    }

    @Test
    void signedAndActiveFalseWhenAgreementExpired() {
        MchProfilePO mch = new MchProfilePO();
        mch.tenantId = "T1";
        mch.mchNo = "M1";
        mch.entryMode = "DIRECT";
        mch.status = "ACTIVE";
        when(mchRepository.selectOne(any())).thenReturn(mch);
        DirectProfilePO direct = new DirectProfilePO();
        direct.channelMchNo = "CH1";
        direct.agreementVersion = "AGV1";
        direct.expireAt = LocalDateTime.now().minusDays(1);
        when(directRepository.selectOne(any())).thenReturn(direct);

        assertThat(service.signedAndActive("T1", "M1")).isFalse();
    }

    @Test
    void signedAndActiveTrueWhenSignedAndNotExpired() {
        MchProfilePO mch = new MchProfilePO();
        mch.tenantId = "T1";
        mch.mchNo = "M1";
        mch.entryMode = "DIRECT";
        mch.status = "ACTIVE";
        when(mchRepository.selectOne(any())).thenReturn(mch);
        DirectProfilePO direct = new DirectProfilePO();
        direct.channelMchNo = "CH1";
        direct.agreementVersion = "AGV1";
        direct.expireAt = LocalDateTime.now().plusYears(1);
        when(directRepository.selectOne(any())).thenReturn(direct);

        assertThat(service.signedAndActive("T1", "M1")).isTrue();
    }

    @Test
    void reSignRequiresNewMerchantNoAndAgreement() {
        MchProfilePO mch = new MchProfilePO();
        mch.tenantId = "T1";
        mch.mchNo = "M1";
        mch.entryMode = "DIRECT";
        when(mchRepository.selectOne(any())).thenReturn(mch);
        when(directRepository.selectOne(any())).thenReturn(new DirectProfilePO());

        // 换商户号 = 重新签约，不允许原地改（§7.1.3）
        assertThatThrownBy(() -> service.reSign(new DirectMerchantService.ReSignCommand(
                "T1", "M1", null, null, null, null, "op1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("重新签约");
    }

    @Test
    void reSignWritesNewAgreementVersionRecord() {
        // S04（§7.1.3）：reSign 新落签约版本记录，不原地覆盖历史；direct_profile 只留最新指向
        com.pay.milipay.merchant.repository.DirectAgreementHistoryRepository historyRepository =
                mock(com.pay.milipay.merchant.repository.DirectAgreementHistoryRepository.class);
        when(historyRepository.insert(any())).thenReturn(1);
        DirectMerchantService versioned = new DirectMerchantServiceImpl(
                mchRepository, directRepository, historyRepository);

        MchProfilePO mch = new MchProfilePO();
        mch.tenantId = "T1";
        mch.mchNo = "M1";
        mch.entryMode = "DIRECT";
        when(mchRepository.selectOne(any())).thenReturn(mch);
        DirectProfilePO direct = new DirectProfilePO();
        direct.tenantId = "T1";
        direct.mchNo = "M1";
        direct.channelCode = "WXPAY";
        direct.channelMchNo = "OLD_MCH";
        direct.agreementVersion = "AGV1";
        when(directRepository.selectOne(any())).thenReturn(direct);

        versioned.reSign(new DirectMerchantService.ReSignCommand(
                "T1", "M1", "NEW_MCH", "AGV2", null, null, "op1"));

        org.mockito.ArgumentCaptor<com.pay.milipay.merchant.repository.model.DirectAgreementHistoryPO>
                captor = org.mockito.ArgumentCaptor.forClass(
                com.pay.milipay.merchant.repository.model.DirectAgreementHistoryPO.class);
        org.mockito.Mockito.verify(historyRepository).insert(captor.capture());
        assertThat(captor.getValue().agreementVersion).isEqualTo("AGV2");
        assertThat(captor.getValue().channelMchNo).isEqualTo("NEW_MCH");
        // 最新生效指向仍在 direct_profile
        assertThat(direct.agreementVersion).isEqualTo("AGV2");
        assertThat(direct.channelMchNo).isEqualTo("NEW_MCH");
        org.mockito.Mockito.verify(directRepository).updateById(direct);
    }

    @Test
    void createRecordsInitialAgreementVersion() {
        com.pay.milipay.merchant.repository.DirectAgreementHistoryRepository historyRepository =
                mock(com.pay.milipay.merchant.repository.DirectAgreementHistoryRepository.class);
        when(historyRepository.insert(any())).thenReturn(1);
        DirectMerchantService versioned = new DirectMerchantServiceImpl(
                mchRepository, directRepository, historyRepository);

        versioned.create(command(false));

        org.mockito.Mockito.verify(historyRepository).insert(any(
                com.pay.milipay.merchant.repository.model.DirectAgreementHistoryPO.class));
    }

    @Test
    void disableCombineTurnsFlagOff() {
        MchProfilePO mch = new MchProfilePO();
        mch.tenantId = "T1";
        mch.mchNo = "M1";
        mch.entryMode = "DIRECT";
        when(mchRepository.selectOne(any())).thenReturn(mch);
        DirectProfilePO direct = new DirectProfilePO();
        direct.combinePayEnabled = 1;
        when(directRepository.selectOne(any())).thenReturn(direct);

        DirectMerchantService.DirectView view = service.disableCombine("T1", "M1", "op1");
        assertThat(view.combinePayEnabled()).isFalse();
    }

    @Test
    void detailRejectsNonDirectMerchant() {
        MchProfilePO indirect = new MchProfilePO();
        indirect.entryMode = "INDIRECT";
        when(mchRepository.selectOne(any())).thenReturn(indirect);

        assertThatThrownBy(() -> service.detail("T1", "M1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("直连商户不存在");
    }
}
