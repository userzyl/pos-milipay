package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.govern.DualConfirmationApi;
import com.pay.milipay.crypto.SecretCipher;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.SettlementAccountRepository;
import com.pay.milipay.merchant.repository.SpProfileRepository;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.SettlementAccountPO;
import com.pay.milipay.merchant.service.impl.SettleAccountServiceImpl;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

/** F09：结算账户申请/复核/T+1 生效。 */
class SettleAccountServiceTest {

    private final SettlementAccountRepository accountRepository =
            mock(SettlementAccountRepository.class);
    private final MchProfileRepository mchRepository = mock(MchProfileRepository.class);
    private final SpProfileRepository spRepository = mock(SpProfileRepository.class);
    private final SecretCipher cipher = mock(SecretCipher.class);
    private final DualConfirmationApi dual = mock(DualConfirmationApi.class);

    @SuppressWarnings("unchecked")
    private SettleAccountServiceImpl service() {
        ObjectProvider<SecretCipher> cipherProvider = mock(ObjectProvider.class);
        when(cipherProvider.getIfAvailable()).thenReturn(cipher);
        ObjectProvider<DualConfirmationApi> dualProvider = mock(ObjectProvider.class);
        when(dualProvider.getIfAvailable()).thenReturn(dual);
        when(cipher.encrypt(any(), anyString())).thenAnswer(inv -> "enc:" + inv.getArgument(1));
        return new SettleAccountServiceImpl(accountRepository, mchRepository, spRepository,
                cipherProvider, dualProvider);
    }

    private MchProfilePO merchant(String name) {
        MchProfilePO po = new MchProfilePO();
        po.tenantId = "M1";
        po.mchNo = "M1";
        po.mchName = name;
        return po;
    }

    @Test
    void applyRejectsNameMismatch() {
        when(mchRepository.selectOne(any())).thenReturn(merchant("甲公司"));
        assertThatThrownBy(() -> service().apply(new SettleAccountService.ApplyCommand(
                "M1", "MCH", "M1", "工商银行", "乙公司", "6222020000001234", "op", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("户名与主体名称不一致");
    }

    @Test
    void applyCreatesPendingAndTakesEffectNextDay() {
        when(mchRepository.selectOne(any())).thenReturn(merchant("甲公司"));
        SettleAccountService.AccountView view = service().apply(
                new SettleAccountService.ApplyCommand("M1", "MCH", "M1", "工商银行",
                        "甲公司", "6222020000001234", "op", "首次绑定"));

        ArgumentCaptor<SettlementAccountPO> captor = ArgumentCaptor.forClass(SettlementAccountPO.class);
        verify(accountRepository).insert(captor.capture());
        SettlementAccountPO po = captor.getValue();
        assertThat(po.status).isEqualTo("PENDING");
        assertThat(po.accountNoMask).isEqualTo("****1234");
        assertThat(po.accountNameCipher).isEqualTo("enc:甲公司");
        assertThat(po.accountNoCipher).isEqualTo("enc:6222020000001234");
        assertThat(po.effectiveAt).isAfter(LocalDateTime.now());
        assertThat(po.effectiveAt.toLocalDate()).isEqualTo(LocalDateTime.now().toLocalDate().plusDays(1));
        assertThat(view.status()).isEqualTo("PENDING");
    }

    @Test
    void reviewRequiresDualConfirmation() {
        SettlementAccountPO pending = pending("SA1", "M1", "MCH", "M1");
        when(accountRepository.selectByAccountId("M1", "SA1")).thenReturn(pending);
        when(accountRepository.selectPendingForUpdate("M1", "MCH", "M1")).thenReturn(pending);
        org.mockito.Mockito.doThrow(new BizException(
                        com.pay.milipay.common.error.CommonErrorCode.NO_PERMISSION, "未双人确认"))
                .when(dual).assertConfirmed(anyString(), anyString(), any(), anyString());

        assertThatThrownBy(() -> service().review(new SettleAccountService.ReviewCommand(
                "M1", "SA1", 9L, "reviewer")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未双人确认");
    }

    /** F09 P2：复核人不得与申请人为同一操作员（双人确认第一道闸在服务层显式收紧）。 */
    @Test
    void reviewRejectsReviewerSameAsApplicant() {
        SettlementAccountPO pending = pending("SA1", "M1", "MCH", "M1");
        pending.applicant = "op1";
        when(accountRepository.selectByAccountId("M1", "SA1")).thenReturn(pending);
        when(accountRepository.selectPendingForUpdate("M1", "MCH", "M1")).thenReturn(pending);

        assertThatThrownBy(() -> service().review(new SettleAccountService.ReviewCommand(
                "M1", "SA1", 9L, "op1")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("复核人不得与申请人相同");
        verify(dual, org.mockito.Mockito.never()).assertConfirmed(anyString(), anyString(), any(), anyString());
        verify(accountRepository, org.mockito.Mockito.never()).updateById(any());
    }

    @Test
    void currentActivatesReviewedAccountAfterEffectiveTime() {
        SettlementAccountPO old = pending("SA0", "M1", "MCH", "M1");
        old.status = "EFFECTIVE";
        SettlementAccountPO pending = pending("SA1", "M1", "MCH", "M1");
        pending.reviewedAt = LocalDateTime.now().minusDays(2);
        pending.effectiveAt = LocalDateTime.now().minusMinutes(1);
        when(accountRepository.selectEffectiveForUpdate("M1", "MCH", "M1")).thenReturn(old);
        when(accountRepository.selectPendingForUpdate("M1", "MCH", "M1")).thenReturn(pending);

        SettleAccountService.AccountView view = service().current("M1", "MCH", "M1");

        assertThat(view.accountId()).isEqualTo("SA1");
        assertThat(view.status()).isEqualTo("EFFECTIVE");
        assertThat(old.status).isEqualTo("DISABLED");
        verify(accountRepository, org.mockito.Mockito.times(2)).updateById(any());
    }

    private static SettlementAccountPO pending(String accountId, String tenantId,
                                               String ownerType, String ownerNo) {
        SettlementAccountPO po = new SettlementAccountPO();
        po.accountId = accountId;
        po.tenantId = tenantId;
        po.ownerType = ownerType;
        po.ownerNo = ownerNo;
        po.status = "PENDING";
        return po;
    }
}
