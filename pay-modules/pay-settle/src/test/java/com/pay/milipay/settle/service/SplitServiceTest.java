package com.pay.milipay.settle.service;

import com.pay.milipay.settle.*;
import com.pay.milipay.settle.service.*;
import com.pay.milipay.settle.repository.*;
import com.pay.milipay.settle.repository.model.*;

import com.pay.milipay.settle.service.impl.SplitServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.settle.repository.model.SplitReceiverPO;
import com.pay.milipay.settle.repository.SplitOrderRepository;
import com.pay.milipay.settle.repository.SplitReceiverRepository;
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

    @Mock private SplitOrderRepository orderMapper;
    @Mock private SplitReceiverRepository receiverMapper;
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
            public com.pay.milipay.kernel.channel.ChannelState splitReverse(SplitCommand c) { return com.pay.milipay.kernel.channel.ChannelState.SUCCESS; }
        };
        service = new SplitServiceImpl(orderMapper, receiverMapper, tradeQueryApi, template, java.util.List.of(adapter));
        when(tradeQueryApi.find("T1", "PAY1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("PAY1", "T1", "M1", "WXPAY", 1000, 1000, "SUCCESS")));
    }

    private SplitReceiverPO receiver(String auth, int cap) {
        SplitReceiverPO r = new SplitReceiverPO();
        r.tenantId = "T1";
        r.receiverNo = "R1";
        r.authStatus = auth;
        r.status = "ACTIVE";
        // 四道授权在真实数据里都会落值；测试固定其余三道为不限制，便于只验证 effective 上限
        r.channelCapBp = 10000;
        r.merchantCapBp = 10000;
        r.riskCapBp = 10000;
        r.effectiveCapBp = cap;
        return r;
    }

    private SplitReceiverPO receiverWithMissingCap(String auth) {
        SplitReceiverPO r = receiver(auth, 3000);
        r.channelCapBp = null;
        r.effectiveCapBp = null;
        return r;
    }

    /** 独立用例重建 service 时的直通事务模板（与 setUp 一致：原地执行回调）。 */
    private TransactionTemplate stubTemplate() {
        TransactionTemplate template = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            org.springframework.transaction.support.TransactionCallback<?> cb = inv.getArgument(0);
            return cb.doInTransaction(null);
        }).when(template).execute(any());
        return template;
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
    void missing_authorization_cap_is_treated_as_zero() {
        // P0-04：任一授权上限缺失即 0，不得用渠道上限兜底
        when(receiverMapper.selectOne(any())).thenReturn(receiverWithMissingCap("AUTHORIZED"));
        assertThatThrownBy(() -> service.apply("T1", "PAY1", "OS1",
                List.of(new SplitService.Share("R1", 100, 1000))))
                .isInstanceOf(BizException.class).hasMessageContaining("上限");
    }

    @Test
    void reverse_requires_reason_and_valid_state() {
        com.pay.milipay.settle.repository.model.SplitOrderPO po = new com.pay.milipay.settle.repository.model.SplitOrderPO();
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
        verify(orderMapper).insert(any(com.pay.milipay.settle.repository.model.SplitOrderPO.class));
    }

    /**
     * F02 P2（37 号报告 §5 F02）：渠道回退返回 UNKNOWN 时不得当成功——
     * status 保持不变、reverse_pending=1、reverse_channel_status=UNKNOWN 并留痕 attempts，
     * 抛"分账回退未确认，退款转人工"，由退款链路转人工（S11）。
     */
    @Test
    void unknown_reverse_marks_pending_and_keeps_status() {
        com.pay.milipay.adapters.spi.ChannelAdapter unknownAdapter =
                new com.pay.milipay.adapters.spi.ChannelAdapter() {
            public String channelCode() { return "WXPAY"; }
            public java.util.Set<String> capabilities() { return java.util.Set.of(); }
            public com.pay.milipay.kernel.channel.ChannelState pay(PayCommand c) {
                return com.pay.milipay.kernel.channel.ChannelState.PROCESSING;
            }
            public com.pay.milipay.kernel.channel.ChannelState query(QueryCommand c) {
                return com.pay.milipay.kernel.channel.ChannelState.PROCESSING;
            }
            public com.pay.milipay.kernel.channel.ChannelState refund(RefundCommand c) {
                return com.pay.milipay.kernel.channel.ChannelState.PROCESSING;
            }
            public com.pay.milipay.kernel.channel.ChannelState close(CloseCommand c) {
                return com.pay.milipay.kernel.channel.ChannelState.PROCESSING;
            }
            public com.pay.milipay.kernel.channel.ChannelState split(SplitCommand c) {
                return com.pay.milipay.kernel.channel.ChannelState.PROCESSING;
            }
            public com.pay.milipay.kernel.channel.ChannelState splitReverse(SplitCommand c) {
                // 反例：渠道返回 UNKNOWN（超时/未知），绝不能收敛为 REVERSED。
                return com.pay.milipay.kernel.channel.ChannelState.UNKNOWN;
            }
        };
        service = new SplitServiceImpl(orderMapper, receiverMapper, tradeQueryApi, stubTemplate(),
                java.util.List.of(unknownAdapter));

        com.pay.milipay.settle.repository.model.SplitOrderPO po =
                new com.pay.milipay.settle.repository.model.SplitOrderPO();
        po.splitNo = "SP1";
        po.status = "SUCCESS";
        po.payNo = "PAY1";
        po.tenantId = "T1";
        po.receiverNo = "R1";
        po.amount = 200L;
        when(orderMapper.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> service.reverse("T1", "SP1", "refund"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未确认");

        // 状态不得被改成 REVERSED；只标记"回退中"并记录渠道未知态与尝试次数。
        assertThat(po.status).isEqualTo("SUCCESS");
        assertThat(po.reversePending).isEqualTo(1);
        assertThat(po.reverseChannelStatus).isEqualTo("UNKNOWN");
        assertThat(po.reverseAttempts).isEqualTo(1);
        verify(orderMapper).update(org.mockito.ArgumentMatchers.eq(po),
                any(com.pay.milipay.settle.repository.Update.class));
    }
}
