package com.pay.milipay.reverse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.reverse.entity.IdempotencyRecordPO;
import com.pay.milipay.reverse.entity.RefundOrderPO;
import com.pay.milipay.reverse.mapper.RefundIdempotencyMapper;
import com.pay.milipay.reverse.mapper.RefundOrderMapper;
import com.pay.milipay.reverse.mapper.RefundOrderTraceMapper;
import com.pay.milipay.reverse.service.RefundService;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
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
class RefundServiceTest {

    @Mock private RefundOrderMapper refundMapper;
    @Mock private RefundOrderTraceMapper traceMapper;
    @Mock private RefundIdempotencyMapper idempotencyMapper;
    @Mock private TradeQueryApi tradeQueryApi;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private TransactionTemplate template;
    private ChannelAdapter adapter;

    @BeforeEach
    void setUp() {
        template = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> c =
                    inv.getArgument(0);
            c.accept(null);
            return null;
        }).when(template).executeWithoutResult(any());
        adapter = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
        };
        when(idempotencyMapper.selectOne(any())).thenReturn(null);
        when(refundMapper.selectList(any())).thenReturn(List.of());
    }

    private RefundService service() {
        return new RefundService(refundMapper, traceMapper, idempotencyMapper, tradeQueryApi,
                List.of(adapter), template, objectMapper, mock(org.springframework.beans.factory.ObjectProvider.class));
    }

    private RefundService.ApplyCommand command(long amount) {
        return new RefundService.ApplyCommand("T0001", "PAY1", "RF_OUT1", amount, "USER", "APP1", "WXPAY");
    }

    private TradeQueryApi.PaySnapshot pay(String status, long amount) {
        return new TradeQueryApi.PaySnapshot("PAY1", "T0001", "M0001", "WXPAY", amount, amount, status);
    }

    @Test
    void refund_success_marks_payment_refunded_and_writes_trace() {
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        doAnswer(inv -> {
            RefundOrderPO po = inv.getArgument(0);
            AtomicReference<RefundOrderPO> ref = stored;
            ref.set(po);
            return 1;
        }).when(refundMapper).insert(any(RefundOrderPO.class));
        when(refundMapper.selectOne(any())).thenAnswer(inv -> stored.get());

        RefundService.RefundView view = service().apply(command(300));

        assertThat(view.status()).isEqualTo("SUCCESS");
        assertThat(view.refundableAfter()).isEqualTo(700);
        verify(tradeQueryApi).markRefunded("T0001", "PAY1", false);
        verify(traceMapper, org.mockito.Mockito.atLeast(2)).insert(any(com.pay.milipay.reverse.entity.RefundOrderTracePO.class));
    }

    private final AtomicReference<RefundOrderPO> stored = new AtomicReference<>();

    @Test
    void request_beyond_refundable_base_is_rejected() {
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        RefundOrderPO occupied = new RefundOrderPO();
        occupied.amount = 900L;
        when(refundMapper.selectList(any())).thenReturn(List.of(occupied));

        assertThatThrownBy(() -> service().apply(command(200)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("可退");
        verify(refundMapper, never()).insert(any(com.pay.milipay.reverse.entity.RefundOrderPO.class));
    }

    @Test
    void unpaid_order_cannot_refund() {
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("PAYING", 1000)));

        assertThatThrownBy(() -> service().apply(command(100)))
                .isInstanceOf(BizException.class);
    }

    @Test
    void same_key_different_params_conflicts() {
        IdempotencyRecordPO idem = new IdempotencyRecordPO();
        idem.requestHash = "other";
        idem.responseJson = "{}";
        when(idempotencyMapper.selectOne(any())).thenReturn(idem);
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));

        assertThatThrownBy(() -> service().apply(command(100)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("幂等");
    }

    @Test
    void simulation_processing_keeps_freeze() {
        ChannelAdapter processing = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
        };
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        doAnswer(inv -> { stored.set(inv.getArgument(0)); return 1; })
                .when(refundMapper).insert(any(RefundOrderPO.class));
        when(refundMapper.selectOne(any())).thenAnswer(inv -> stored.get());
        RefundService s = new RefundService(refundMapper, traceMapper, idempotencyMapper, tradeQueryApi,
                List.of(processing), template, objectMapper, mock(org.springframework.beans.factory.ObjectProvider.class));

        RefundService.RefundView view = s.apply(command(100));

        assertThat(view.status()).isEqualTo("PROCESSING");
        verify(tradeQueryApi, never()).markRefunded(any(), any(), anyBoolean());
    }
}
