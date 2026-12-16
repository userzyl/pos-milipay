package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.channel.ChannelAdapterProviderApi;
import com.pay.milipay.contracts.channel.ChannelApplymentApi;
import com.pay.milipay.crypto.SecretCipher;
import com.pay.milipay.merchant.mapper.ApplymentMapper;
import com.pay.milipay.merchant.repository.model.ApplymentPO;
import com.pay.milipay.merchant.service.impl.MerchantApplymentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** P-D3：进件回执只有 FINISHED + sub_mchid 才置开通。 */
class MerchantApplymentServiceTest {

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

    private ApplymentPO po;
    private MerchantApplymentService service;
    private com.pay.milipay.merchant.mapper.MchProfileMapper mchProfileMapper;

    @BeforeEach
    void setUp() {
        po = new ApplymentPO();
        po.id = 1L;
        po.tenantId = "M1";
        po.mchNo = "M1";
        po.applyNo = "AP1";
        po.businessCode = "AP1";
        po.channelCode = "WXPAY";
        po.sourceNo = "S1";
        po.step = "SUBMITTED";
        po.reportStatus = "UNSUBMITTED";
        mchProfileMapper = mock(com.pay.milipay.merchant.mapper.MchProfileMapper.class);
        service = new MerchantApplymentServiceImpl(mock(ChannelAdapterProviderApi.class),
                mock(ApplymentMapper.class), new FakeCipher());
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "mchProfileMapper", mchProfileMapper);
    }

    private static ChannelApplymentApi.ChannelApplymentView view(String state, String subMchid,
                                                                 boolean finished) {
        return new ChannelApplymentApi.ChannelApplymentView("AP1", "CH-AP-1", subMchid,
                null, state, null, null, finished);
    }

    @Test
    void finishedWithSubMchidActivates() {
        boolean opened = service.applyReceipt(po, view("APPLYMENT_STATE_FINISHED",
                "1900000109", true));

        assertThat(opened).isTrue();
        assertThat(po.step).isEqualTo("ACTIVATED");
        assertThat(po.reportStatus).isEqualTo("ACTIVE");
        assertThat(po.subMchidCipher).contains("1900000109");
        // F14 断链修复：开通后回写 mch_profile.report_status
        org.mockito.Mockito.verify(mchProfileMapper)
                .updateReportStatus("M1", "M1", "REPORTED");
    }

    @Test
    void finishedWithoutSubMchidStaysNotOpen() {
        boolean opened = service.applyReceipt(po, view("APPLYMENT_STATE_FINISHED", null, false));

        assertThat(opened).isFalse();
        assertThat(po.step).isEqualTo("REPORTING");
        assertThat(po.reportStatus).isEqualTo("NEED_SIGN");
    }

    @Test
    void needSignDoesNotOpen() {
        boolean opened = service.applyReceipt(po, view("APPLYMENT_STATE_TO_BE_SIGNED",
                "1900000109", false));

        assertThat(opened).isFalse();
        assertThat(po.step).isEqualTo("REPORTING");
        assertThat(po.reportStatus).isEqualTo("NEED_SIGN");
    }

    @Test
    void rejectedGoesToRejectedStaging() {
        // S04（§6.3 驳回可重提）：REJECTED 落 REJECTED 停留态（不再终态，
        // 补件后 REJECTED→SUBMITTED 重入审核），轮询停止
        service.applyReceipt(po, view("APPLYMENT_STATE_REJECTED", null, false));

        assertThat(po.step).isEqualTo("REJECTED");
        assertThat(po.reportStatus).isEqualTo("REJECTED");
        assertThat(po.nextPollAt).isNull();
    }

    @Test
    void rejectedParsesAuditDetailIntoTwoLayerReasons() {
        // P-D3 P2（§4.13.2 驳回补件）：audit_detail 解析落双层驳回原因
        String auditDetail = "[{\"param_name\":\"id_card_info.name\","
                + "\"reject_reason\":\"姓名与证件不一致\"},"
                + "{\"param_name\":\"account_info.bank_address_code\","
                + "\"reject_reason\":\"省市编码错误\"}]";
        ChannelApplymentApi.ChannelApplymentView rejected =
                new ChannelApplymentApi.ChannelApplymentView("AP1", "CH-AP-1", null,
                        null, "APPLYMENT_STATE_REJECTED", "驳回", auditDetail, false);

        service.applyReceipt(po, rejected);

        assertThat(po.channelRejectReason).contains("id_card_info.name")
                .contains("姓名与证件不一致")
                .contains("account_info.bank_address_code");
        assertThat(po.platformExplain).contains("请补正以下被驳回字段")
                .contains("id_card_info.name")
                .contains("account_info.bank_address_code");
        assertThat(po.rejectReason).isNotBlank();
    }

    @Test
    void unknownStateRaisesAlertThroughAlertApi() {
        com.pay.milipay.contracts.govern.AlertApi alertApi =
                mock(com.pay.milipay.contracts.govern.AlertApi.class);
        when(alertApi.existsOpen(any(), any())).thenReturn(false);
        org.springframework.beans.factory.ObjectProvider<
                com.pay.milipay.contracts.govern.AlertApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(alertApi);
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "alertApiProvider", provider);

        service.applyReceipt(po, view("APPLYMENT_STATE_BRAND_NEW", null, false));

        org.mockito.Mockito.verify(alertApi).raise(
                eq(com.pay.milipay.contracts.govern.AlertApi.LEVEL_P2),
                eq("APPLYMENT_UNKNOWN_STATE"), any());
    }

    @Test
    void knownStateDoesNotRaiseUnknownAlert() {
        com.pay.milipay.contracts.govern.AlertApi alertApi =
                mock(com.pay.milipay.contracts.govern.AlertApi.class);
        org.springframework.beans.factory.ObjectProvider<
                com.pay.milipay.contracts.govern.AlertApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(alertApi);
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "alertApiProvider", provider);

        service.applyReceipt(po, view("APPLYMENT_STATE_FINISHED", "1900000109", true));

        org.mockito.Mockito.verify(alertApi,
                org.mockito.Mockito.never()).raise(any(), any(), any());
    }

    @Test
    void unknownStateNeverOpens() {
        boolean opened = service.applyReceipt(po, view("APPLYMENT_STATE_BRAND_NEW", null, false));

        assertThat(opened).isFalse();
        assertThat(po.step).isNotEqualTo("ACTIVATED");
        assertThat(po.nextPollAt).isNotNull();
    }
}
