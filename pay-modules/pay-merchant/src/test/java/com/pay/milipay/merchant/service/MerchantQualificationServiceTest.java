package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.crypto.SecretCipher;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.MerchantQualificationRepository;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.MerchantQualificationPO;
import com.pay.milipay.merchant.service.impl.MerchantQualificationServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;

/** S04 / §6.12：资质台账（一证一档：登记/换证版本化 + 到期巡检告警）。 */
class MerchantQualificationServiceTest {

    private MerchantQualificationRepository qualificationMapper;
    private MchProfileRepository mchMapper;
    private AlertApi alertApi;
    private MerchantQualificationService service;

    private static final class FakeCipher implements SecretCipher {
        @Override
        public String encrypt(String tenantId, String plaintext) {
            return "enc(" + tenantId + ":" + plaintext + ")";
        }

        @Override
        public String decrypt(String tenantId, String ciphertext) {
            return ciphertext.substring(("enc(" + tenantId + ":").length(),
                    ciphertext.length() - 1);
        }

        @Override
        public String keyId() {
            return "test";
        }
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        qualificationMapper = mock(MerchantQualificationRepository.class);
        mchMapper = mock(MchProfileRepository.class);
        alertApi = mock(AlertApi.class);
        when(alertApi.existsOpen(any(), any())).thenReturn(false);
        ObjectProvider<SecretCipher> cipherProvider = mock(ObjectProvider.class);
        when(cipherProvider.getIfAvailable()).thenReturn(new FakeCipher());
        ObjectProvider<AlertApi> alertProvider = mock(ObjectProvider.class);
        when(alertProvider.getIfAvailable()).thenReturn(alertApi);
        PlatformTransactionManager txManager = mock(PlatformTransactionManager.class);
        service = new MerchantQualificationServiceImpl(qualificationMapper, mchMapper,
                cipherProvider, alertProvider, txManager);
    }

    private MchProfilePO mch() {
        MchProfilePO po = new MchProfilePO();
        po.tenantId = "M1";
        po.mchNo = "M1";
        po.spNo = "0";
        return po;
    }

    private MerchantQualificationService.CreateCommand command(String type, String expire) {
        return new MerchantQualificationService.CreateCommand("M1", "M1", null, type,
                "营业执照", "91310000MA1FL5XXXX", LocalDateTime.now(),
                expire == null ? null : LocalDateTime.parse(expire),
                "市场监督管理局", "oss://bucket/license.jpg", "WXPAY", null, "op1");
    }

    @Test
    void createEncryptsCertNoAndStoresTailOnly() {
        when(mchMapper.selectOne(any())).thenReturn(mch());
        when(qualificationMapper.selectOne(any())).thenReturn(null);
        when(qualificationMapper.insert(any())).thenReturn(1);

        MerchantQualificationService.QualificationView view = service.create(
                command("LICENSE", null));

        assertThat(view.certNoPresent()).isTrue();
        assertThat(view.certNoTail()).isEqualTo("XXXX");
        ArgumentCaptor<MerchantQualificationPO> captor =
                ArgumentCaptor.forClass(MerchantQualificationPO.class);
        verify(qualificationMapper).insert(captor.capture());
        assertThat(captor.getValue().certNoCipher).isEqualTo("enc(M1:91310000MA1FL5XXXX)");
        assertThat(captor.getValue().versionNo).isEqualTo(1);
        assertThat(captor.getValue().status).isEqualTo("PENDING");
    }

    @Test
    void renewIssuesNewVersionAndRetiresOld() {
        // 换证 = 版本递增新行，旧版本置 RETIRED 保留可回溯（§6.12.4）
        when(mchMapper.selectOne(any())).thenReturn(mch());
        MerchantQualificationPO latest = new MerchantQualificationPO();
        latest.id = 9L;
        latest.tenantId = "M1";
        latest.status = "APPROVED";
        latest.versionNo = 2;
        when(qualificationMapper.selectOne(any())).thenReturn(latest);
        when(qualificationMapper.insert(any())).thenReturn(1);

        MerchantQualificationService.QualificationView view = service.create(
                command("LICENSE", null));

        assertThat(view.versionNo()).isEqualTo(3);
        assertThat(latest.status).isEqualTo("RETIRED");
        verify(qualificationMapper).update(any(), any());
    }

    @Test
    void createRejectsUnknownTypeAndMissingMerchant() {
        assertThatThrownBy(() -> service.create(command("UNKNOWN_TYPE", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("资质类型非法");
        when(mchMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> service.create(command("LICENSE", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("商户不存在");
    }

    @Test
    void expirePatrolWarns7DaysAndExpires() {
        LocalDateTime now = LocalDateTime.now();
        MerchantQualificationPO soon = new MerchantQualificationPO();
        soon.tenantId = "M1";
        soon.mchNo = "M1";
        soon.qualType = "LICENSE";
        soon.status = "APPROVED";
        soon.versionNo = 1;
        soon.expireAt = now.plusDays(6);
        MerchantQualificationPO expired = new MerchantQualificationPO();
        expired.tenantId = "M1";
        expired.mchNo = "M1";
        expired.qualType = "LEGAL_ID";
        expired.status = "APPROVED";
        expired.versionNo = 1;
        expired.expireAt = now.minusDays(1);
        when(qualificationMapper.selectList(any())).thenReturn(List.of(soon, expired));
        when(qualificationMapper.update(any(), any())).thenReturn(1);

        int processed = service.expirePatrol(now);

        assertThat(processed).isEqualTo(2);
        // 7 天内到期 → 7 天档告警
        verify(alertApi).raise(any(), eq("QUALIFICATION_EXPIRE_7D"),
                eq("M1:M1:LICENSE:v1"));
        // 已到期 → 置 EXPIRED + 过期告警
        assertThat(expired.status).isEqualTo("EXPIRED");
        verify(alertApi).raise(any(), eq("QUALIFICATION_EXPIRED"), eq("M1:M1:LEGAL_ID:v1"));
        verify(qualificationMapper, org.mockito.Mockito.times(1)).update(any(), any());
    }

    @Test
    void expirePatrolWarns30DaysWithoutStatusChange() {
        LocalDateTime now = LocalDateTime.now();
        MerchantQualificationPO month = new MerchantQualificationPO();
        month.tenantId = "M1";
        month.mchNo = "M1";
        month.qualType = "FOOD_LICENSE";
        month.status = "APPROVED";
        month.versionNo = 1;
        month.expireAt = now.plusDays(28);
        when(qualificationMapper.selectList(any())).thenReturn(List.of(month));

        int processed = service.expirePatrol(now);

        assertThat(processed).isEqualTo(1);
        assertThat(month.status).isEqualTo("APPROVED");
        verify(alertApi).raise(any(), eq("QUALIFICATION_EXPIRE_30D"),
                eq("M1:M1:FOOD_LICENSE:v1"));
        verify(qualificationMapper, org.mockito.Mockito.never()).update(any(), any());
    }

    @Test
    void expirePatrolWarns15DaysTier() {
        // 39 号清单遗留（§6.12 ①）：15 天档告警（existsOpen 防刷屏逻辑同其它档）
        LocalDateTime now = LocalDateTime.now();
        MerchantQualificationPO halfMonth = new MerchantQualificationPO();
        halfMonth.tenantId = "M1";
        halfMonth.mchNo = "M1";
        halfMonth.qualType = "LICENSE";
        halfMonth.status = "APPROVED";
        halfMonth.versionNo = 1;
        halfMonth.expireAt = now.plusDays(15);
        when(qualificationMapper.selectList(any())).thenReturn(List.of(halfMonth));

        int processed = service.expirePatrol(now);

        assertThat(processed).isEqualTo(1);
        assertThat(halfMonth.status).isEqualTo("APPROVED");
        verify(alertApi).raise(any(), eq("QUALIFICATION_EXPIRE_15D"),
                eq("M1:M1:LICENSE:v1"));
        verify(qualificationMapper, org.mockito.Mockito.never()).update(any(), any());
    }

    @Test
    void expiringGroupsByMerchantAndCountsQualifications() {
        // 39 号清单遗留（§6.12 ③）：30 天内到期商户数 + 清单（按商户去重，最早到期升序）
        LocalDateTime now = LocalDateTime.now();
        MerchantQualificationPO a1 = new MerchantQualificationPO();
        a1.tenantId = "M1";
        a1.mchNo = "M1";
        a1.expireAt = now.plusDays(5);
        MerchantQualificationPO a2 = new MerchantQualificationPO();
        a2.tenantId = "M1";
        a2.mchNo = "M1";
        a2.expireAt = now.plusDays(20);
        MerchantQualificationPO b1 = new MerchantQualificationPO();
        b1.tenantId = "M2";
        b1.mchNo = "M2";
        b1.expireAt = now.plusDays(10);
        when(qualificationMapper.selectList(any())).thenReturn(List.of(a1, a2, b1));

        MerchantQualificationService.ExpiringView view = service.expiring(30, now);

        assertThat(view.days()).isEqualTo(30);
        assertThat(view.merchantCount()).isEqualTo(2);
        assertThat(view.merchants().get(0).tenantId()).isEqualTo("M1");
        assertThat(view.merchants().get(0).expiringCount()).isEqualTo(2);
        assertThat(view.merchants().get(0).earliestExpireAt()).isEqualTo(now.plusDays(5));
        assertThat(view.merchants().get(1).mchNo()).isEqualTo("M2");
    }

    @Test
    void expiringRejectsNonPositiveDays() {
        assertThatThrownBy(() -> service.expiring(0, LocalDateTime.now()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("days");
    }

    @Test
    void openAlertSkipsDuplicateRaise() {
        LocalDateTime now = LocalDateTime.now();
        MerchantQualificationPO month = new MerchantQualificationPO();
        month.tenantId = "M1";
        month.mchNo = "M1";
        month.qualType = "LICENSE";
        month.status = "APPROVED";
        month.versionNo = 1;
        month.expireAt = now.plusDays(28);
        when(qualificationMapper.selectList(any())).thenReturn(List.of(month));
        when(alertApi.existsOpen(any(), any())).thenReturn(true);

        service.expirePatrol(now);

        // existsOpen=true：不重复上报，避免刷屏淹没真告警
        verify(alertApi, org.mockito.Mockito.never()).raise(any(), any(), any());
    }
}
