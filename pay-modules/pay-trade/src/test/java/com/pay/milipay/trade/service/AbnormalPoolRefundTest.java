package com.pay.milipay.trade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.notify.NotifyApi;
import com.pay.milipay.trade.repository.AbnormalOrderRepository;
import com.pay.milipay.trade.repository.model.AbnormalOrderPO;
import com.pay.milipay.trade.service.impl.AbnormalPoolServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** F04：异常单落渠道实收金额，处置为 REFUND_PENDING 时投递退款事件。 */
class AbnormalPoolRefundTest {

    private AbnormalOrderRepository repository;
    private NotifyApi notifyApi;
    private AbnormalPoolServiceImpl service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        repository = mock(AbnormalOrderRepository.class);
        notifyApi = mock(NotifyApi.class);
        ObjectProvider<NotifyApi> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(notifyApi);
        service = new AbnormalPoolServiceImpl(repository);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "notifyApiProvider",
                provider);
    }

    @Test
    void openStoresChannelAmount() {
        when(repository.selectOne(any())).thenReturn(null);

        AbnormalOrderPO po = service.open("PAY1", "M1", "STATUS_CONFLICT", 9900L);

        assertThat(po.channelAmount).isEqualTo(9900L);
        verify(repository).insert(any(AbnormalOrderPO.class));
    }

    @Test
    void refundPendingPublishesRefundEvent() {
        AbnormalOrderPO existing = new AbnormalOrderPO();
        existing.id = 1L;
        existing.tenantId = "M1";
        existing.payNo = "PAY1";
        existing.poolType = "STATUS_CONFLICT";
        existing.status = "OPEN";
        existing.channelAmount = 9900L;
        when(repository.selectOne(any())).thenReturn(existing);

        service.dispose("M1", "PAY1", "STATUS_CONFLICT",
                AbnormalPoolService.Disposition.REFUND_PENDING, "FAILED_X_SUCCESS", "op1");

        assertThat(existing.status).isEqualTo("RESOLVED");
        verify(notifyApi).publish(any(NotifyApi.NotifyEvent.class));
    }
}
