package com.pay.milipay.merchant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.channel.ChannelQueryApi;
import com.pay.milipay.merchant.repository.MchChangeRepository;
import com.pay.milipay.merchant.repository.MchProfileRepository;
import com.pay.milipay.merchant.repository.MerchantOutboxMessageRepository;
import com.pay.milipay.merchant.repository.model.MchChangePO;
import com.pay.milipay.merchant.repository.model.MchProfilePO;
import com.pay.milipay.merchant.repository.model.MerchantOutboxMessagePO;
import com.pay.milipay.merchant.service.impl.MerchantAdminServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** B5R4-P3-4：DM submit 落 mch_change + outbox 效果断言。 */
class MerchantProfileSubmitTest {

    private final MchProfileRepository mchMapper = mock(MchProfileRepository.class);
    private final MchChangeRepository changeRepository = mock(MchChangeRepository.class);
    private final MerchantOutboxMessageRepository outboxRepository =
            mock(MerchantOutboxMessageRepository.class);
    private final MerchantAdminService service = new MerchantAdminServiceImpl(mchMapper,
            null, null, null, null, null, null, null, null,
            changeRepository, outboxRepository, mock(ChannelQueryApi.class),
            mock(org.springframework.beans.factory.ObjectProvider.class),
            mock(com.pay.milipay.merchant.repository.SpContractRepository.class),
            mock(com.pay.milipay.merchant.repository.SpDepositRepository.class));

    @Test
    void submitWritesPendingChangeAndOutboxEvent() {
        MchProfilePO mch = new MchProfilePO();
        mch.tenantId = "t1"; mch.mchNo = "M1"; mch.entryMode = "DIRECT"; mch.status = "ACTIVE";
        when(mchMapper.selectOne(any())).thenReturn(mch);
        when(changeRepository.selectOne(any())).thenReturn(null);

        var view = service.submitMerchantProfile("t1", "M1", "U1");

        ArgumentCaptor<MchChangePO> change = ArgumentCaptor.forClass(MchChangePO.class);
        verify(changeRepository).insert(change.capture());
        assertThat(change.getValue().status).isEqualTo("PENDING");
        assertThat(change.getValue().changeType).isEqualTo("SUBJECT");
        ArgumentCaptor<MerchantOutboxMessagePO> event =
                ArgumentCaptor.forClass(MerchantOutboxMessagePO.class);
        verify(outboxRepository).insert(event.capture());
        assertThat(event.getValue().eventType).isEqualTo("MCH_PROFILE_SUBMITTED");
        assertThat(event.getValue().aggregateId).isEqualTo("M1");
        assertThat(view.status()).isEqualTo("PENDING");
    }

    @Test
    void existingPendingChangeIsReturnedWithoutNewWrites() {
        MchProfilePO mch = new MchProfilePO();
        mch.tenantId = "t1"; mch.mchNo = "M1"; mch.entryMode = "DIRECT";
        when(mchMapper.selectOne(any())).thenReturn(mch);
        MchChangePO pending = new MchChangePO();
        pending.id = 9L; pending.changeNo = "CH0"; pending.tenantId = "t1";
        pending.mchNo = "M1"; pending.changeType = "SUBJECT"; pending.status = "PENDING";
        pending.materialDocRef = "DIRECT_PROFILE"; pending.rateVersionNo = ""; pending.operator = "U0";
        when(changeRepository.selectOne(any())).thenReturn(pending);

        var view = service.submitMerchantProfile("t1", "M1", "U1");

        assertThat(view.changeNo()).isEqualTo("CH0");
        verify(changeRepository, org.mockito.Mockito.never()).insert(any());
        verify(outboxRepository, org.mockito.Mockito.never()).insert(any());
    }
}
