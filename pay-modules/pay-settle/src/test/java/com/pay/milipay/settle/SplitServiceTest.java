package com.pay.milipay.settle;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.settle.entity.SplitReceiverPO;
import com.pay.milipay.settle.mapper.SplitOrderMapper;
import com.pay.milipay.settle.mapper.SplitReceiverMapper;
import com.pay.milipay.settle.service.SplitService;
import java.util.List;
import java.util.Optional;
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
class SplitServiceTest {

    @Mock private SplitOrderMapper orderMapper;
    @Mock private SplitReceiverMapper receiverMapper;
    @Mock private TradeQueryApi tradeQueryApi;

    private SplitService service;

    @BeforeEach
    void setUp() {
        TransactionTemplate template = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            org.springframework.transaction.support.TransactionCallback<?> cb = inv.getArgument(0);
            return cb.doInTransaction(null);
        }).when(template).execute(any());
        com.pay.milipay.adapters.spi.ChannelAdapter adapter = new com.pay.milipay.adapters.spi.ChannelAdapter() {
            public String channelCode() { return "WXPAY"; }
            public java.util.Set<String> capabilities() { return java.util.Set.of(); }
            public com.pay.milipay.kernel.channel.ChannelState pay(PayCommand c) { return com.pay.milipay.kernel.channel.ChannelState.PROCESSING; }
            public com.pay.milipay.kernel.channel.ChannelState query(QueryCommand c) { return com.pay.milipay.kernel.channel.ChannelState.PROCESSING; }
            public com.pay.milipay.kernel.channel.ChannelState refund(RefundCommand c) { return com.pay.milipay.kernel.channel.ChannelState.PROCESSING; }
            public com.pay.milipay.kernel.channel.ChannelState close(CloseCommand c) { return com.pay.milipay.kernel.channel.ChannelState.PROCESSING; }
            public com.pay.milipay.kernel.channel.ChannelState split(SplitCommand c) { return com.pay.milipay.kernel.channel.ChannelState.PROCESSING; }
        };
        service = new SplitService(orderMapper, receiverMapper, tradeQueryApi, template, java.util.List.of(adapter));
        when(tradeQueryApi.find("T1", "PAY1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("PAY1", "T1", "M1", "WXPAY", 1000, 1000, "SUCCESS")));
    }

    private SplitReceiverPO receiver(String auth, int cap) {
        SplitReceiverPO r = new SplitReceiverPO();
        r.tenantId = "T1";
        r.receiverNo = "R1";
        r.authStatus = auth;
        r.status = "ACTIVE";
        r.effectiveCapBp = cap;
        return r;
    }

    @Test
    void unauthorized_receiver_is_rejected() {
        when(receiverMapper.selectOne(any())).thenReturn(receiver("PENDING", 3000));
        assertThatThrownBy(() -> service.apply("T1", "PAY1", "OS1",
                List.of(new SplitService.Share("R1", 100, 1000))))
                .isInstanceOf(BizException.class).hasMessageContaining("未授权");
    }

    @Test
    void cap_exceeded_is_rejected() {
        when(receiverMapper.selectOne(any())).thenReturn(receiver("AUTHORIZED", 1000));
        assertThatThrownBy(() -> service.apply("T1", "PAY1", "OS1",
                List.of(new SplitService.Share("R1", 200, 2000))))
                .isInstanceOf(BizException.class).hasMessageContaining("上限");
    }

    @Test
    void reverse_requires_reason_and_valid_state() {
        com.pay.milipay.settle.entity.SplitOrderPO po = new com.pay.milipay.settle.entity.SplitOrderPO();
        po.splitNo = "SP1";
        po.status = "PROCESSING";
        po.payNo = "PAY1";
        po.receiverNo = "R1";
        po.amount = 200L;
        when(orderMapper.selectOne(any())).thenReturn(po);
        when(tradeQueryApi.find("T1", "PAY1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("PAY1", "T1", "M1", "WXPAY", 1000, 1000, "SUCCESS")));
        assertThatThrownBy(() -> service.reverse("T1", "SP1", " "))
                .isInstanceOf(BizException.class);
        assertThat(service.reverse("T1", "SP1", "refund").status).isEqualTo("REVERSED");
    }

    @Test
    void valid_split_creates_orders() {
        when(receiverMapper.selectOne(any())).thenReturn(receiver("AUTHORIZED", 3000));
        List<?> result = service.apply("T1", "PAY1", "OS1",
                List.of(new SplitService.Share("R1", 200, 2000)));
        assertThat(result).hasSize(1);
        verify(orderMapper).insert(any(com.pay.milipay.settle.entity.SplitOrderPO.class));
    }
}
