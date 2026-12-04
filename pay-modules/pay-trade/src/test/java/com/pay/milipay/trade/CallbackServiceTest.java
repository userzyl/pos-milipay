package com.pay.milipay.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.trade.entity.AbnormalOrderPO;
import com.pay.milipay.trade.entity.PayOrderPO;
import com.pay.milipay.trade.mapper.AbnormalOrderMapper;
import com.pay.milipay.trade.mapper.CallbackRecordMapper;
import com.pay.milipay.trade.mapper.PayOrderMapper;
import com.pay.milipay.trade.mapper.PayOrderTraceMapper;
import com.pay.milipay.trade.service.AbnormalPoolService;
import com.pay.milipay.trade.service.TradeCallbackService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CallbackServiceTest {

    @Mock private AppCredentialApi appApi;
    @Mock private PayOrderMapper orderMapper;
    @Mock private PayOrderTraceMapper traceMapper;
    @Mock private CallbackRecordMapper callbackMapper;
    @Mock private AbnormalOrderMapper abnormalMapper;

    private TradeCallbackService service;

    @BeforeEach
    void setUp() {
        TransactionTemplate template = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> c =
                    inv.getArgument(0);
            c.accept(null);
            return null;
        }).when(template).executeWithoutResult(any());
        service = new TradeCallbackService(appApi, orderMapper, traceMapper, callbackMapper,
                new AbnormalPoolService(abnormalMapper), template);
        when(appApi.find("APP1")).thenReturn(Optional.of(new AppCredentialApi.AppSnapshot(
                "APP1", "T0001", "M0001", "ACTIVE", "HMAC_SHA256", Set.of("127.0.0.1"))));
        when(callbackMapper.selectOne(any())).thenReturn(null);
    }

    private PayOrderPO order(String status) {
        PayOrderPO po = new PayOrderPO();
        po.payNo = "PAY1";
        po.tenantId = "T0001";
        po.outTradeNo = "OUT1";
        po.amount = 1000L;
        po.status = status;
        return po;
    }

    @Test
    void success_callback_updates_order_and_trace() {
        when(orderMapper.selectOne(any())).thenReturn(order("PAYING"));

        assertThat(service.apply("ALIPAY", "E1", "APP1", "OUT1", 1000, "SUCCESS")).isTrue();
        verify(traceMapper).insert(any(com.pay.milipay.trade.entity.PayOrderTracePO.class));
        verify(orderMapper).updateById(any(PayOrderPO.class));
        verify(callbackMapper).insert(any(com.pay.milipay.trade.entity.CallbackRecordPO.class));
    }

    @Test
    void amount_mismatch_is_recorded_and_not_converged() {
        when(orderMapper.selectOne(any())).thenReturn(order("PAYING"));

        assertThat(service.apply("ALIPAY", "E2", "APP1", "OUT1", 900, "SUCCESS")).isFalse();
        verify(orderMapper, org.mockito.Mockito.never()).updateById(any(PayOrderPO.class));
    }

    @Test
    void duplicate_event_is_ignored() {
        com.pay.milipay.trade.entity.CallbackRecordPO rec =
                new com.pay.milipay.trade.entity.CallbackRecordPO();
        when(callbackMapper.selectOne(any())).thenReturn(rec);

        assertThat(service.apply("ALIPAY", "E1", "APP1", "OUT1", 1000, "SUCCESS")).isTrue();
        verify(orderMapper, org.mockito.Mockito.never()).updateById(any(PayOrderPO.class));
    }

    @Test
    void unknown_status_opens_abnormal_pool() {
        when(orderMapper.selectOne(any())).thenReturn(order("PAYING"));
        when(abnormalMapper.selectOne(any())).thenReturn(null);

        service.apply("ALIPAY", "E3", "APP1", "OUT1", 1000, "UNKNOWN");
        verify(abnormalMapper).insert(any(AbnormalOrderPO.class));
    }

    @Test
    void expired_abnormal_order_closes_as_ignored() {
        AbnormalOrderPO po = new AbnormalOrderPO();
        po.payNo = "PAY1";
        po.status = "OPEN";
        po.deadlineAt = LocalDateTime.now().minusHours(1);
        when(abnormalMapper.selectList(any())).thenReturn(List.of(po));

        assertThat(new AbnormalPoolService(abnormalMapper).autoCloseExpired(LocalDateTime.now()))
                .isEqualTo(1);
        assertThat(po.status).isEqualTo("CLOSED");
        assertThat(po.resolution).isEqualTo("IGNORED");
    }
}
