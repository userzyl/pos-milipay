package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.merchant.repository.AgentRelationRepository;
import com.pay.milipay.merchant.repository.ApplymentRepository;
import com.pay.milipay.merchant.repository.DirectProfileRepository;
import com.pay.milipay.merchant.repository.MchAppRepository;
import com.pay.milipay.merchant.repository.MchChangeRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.MerchantOutboxMessageRepository;
import com.pay.milipay.merchant.repository.PromoterRelationRepository;
import com.pay.milipay.merchant.repository.PromoterRepository;
import com.pay.milipay.merchant.repository.SpContractRepository;
import com.pay.milipay.merchant.repository.SpDepositRepository;
import com.pay.milipay.merchant.repository.SpProfileRepository;
import com.pay.milipay.merchant.repository.WebhookEndpointRepository;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.service.impl.MerchantAdminServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** M-04：商户档案创建入口的必填与入口模式一致性。 */
class MerchantAdminCreateTest {

    private final MchProfileRepository mchMapper = mock(MchProfileRepository.class);
    private final MerchantAdminService service = new MerchantAdminServiceImpl(mchMapper,
            mock(SpProfileRepository.class), mock(DirectProfileRepository.class),
            mock(MchAppRepository.class), mock(WebhookEndpointRepository.class),
            mock(ApplymentRepository.class), mock(AgentRelationRepository.class),
            mock(PromoterRepository.class), mock(PromoterRelationRepository.class),
            mock(MchChangeRepository.class), mock(MerchantOutboxMessageRepository.class),
            mock(ChannelQueryApi.class), mock(org.springframework.beans.factory.ObjectProvider.class),
            mock(SpContractRepository.class), mock(SpDepositRepository.class));

    @Test
    void indirect_merchant_is_created_as_applying() {
        MerchantAdminService.MchView view = service.createMerchant(
                new MerchantAdminService.CreateMchCommand("M1", "M1", "商户1", "SP1",
                        "INDIRECT", "5411", null, null));

        assertThat(view.status()).isEqualTo("APPLYING");
        assertThat(view.entryMode()).isEqualTo("INDIRECT");
        ArgumentCaptor<MchProfilePO> captor = ArgumentCaptor.forClass(MchProfilePO.class);
        verify(mchMapper).insert(captor.capture());
        assertThat(captor.getValue().spNo).isEqualTo("SP1");
    }

    @Test
    void direct_merchant_requires_channel_and_source() {
        assertThatThrownBy(() -> service.createMerchant(
                new MerchantAdminService.CreateMchCommand("M1", "M1", "商户1", null,
                        "DIRECT", "5411", "WXPAY", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("渠道与号源");
    }

    @Test
    void duplicate_merchant_number_is_rejected() {
        when(mchMapper.selectOne(any())).thenReturn(new MchProfilePO());

        assertThatThrownBy(() -> service.createMerchant(
                new MerchantAdminService.CreateMchCommand("M1", "M1", "商户1", "SP1",
                        "INDIRECT", "5411", null, null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已存在");
    }
}
