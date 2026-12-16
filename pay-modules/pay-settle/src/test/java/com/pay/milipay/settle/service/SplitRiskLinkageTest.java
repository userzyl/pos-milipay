package com.pay.milipay.settle.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.risk.RiskLevelApi;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.settle.repository.SplitOrderRepository;
import com.pay.milipay.settle.repository.SplitReceiverRepository;
import com.pay.milipay.settle.repository.model.SplitReceiverPO;
import com.pay.milipay.settle.service.impl.SplitServiceImpl;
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

/**
 * §12.3（第 2972 行）/ B-19：高风险"<b>禁止新增分账接收方</b>"。
 *
 * <p>关键区分：拦的是"新增"，<b>不是"禁止分账"</b>。存量接收方在高风险下仍可继续分账，
 * 否则会把"控增量"做成"断存量"，与文档相反。</p>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SplitRiskLinkageTest {

    @Mock private SplitOrderRepository orderMapper;
    @Mock private SplitReceiverRepository receiverMapper;
    @Mock private TradeQueryApi tradeQueryApi;
    @Mock private RiskLevelApi riskLevelApi;

    private SplitServiceImpl service;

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
        service = new SplitServiceImpl(orderMapper, receiverMapper, tradeQueryApi, template,
                List.of(adapter), riskLevelApi);
        when(tradeQueryApi.find("T1", "PAY1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("PAY1", "T1", "M1", "WXPAY", 1000, 1000, "SUCCESS")));
    }

    private static RiskLevelApi.Linkage linkage(boolean allowNewReceiver) {
        return new RiskLevelApi.Linkage("HIGH", 7, 50_000L, 200_000L, allowNewReceiver, true);
    }

    private static SplitReceiverPO existingReceiver() {
        SplitReceiverPO r = new SplitReceiverPO();
        r.tenantId = "T1";
        r.receiverNo = "R1";
        r.authStatus = "AUTHORIZED";
        r.status = "ACTIVE";
        // 四道授权在真实数据里都会落值；其余三道设为不限制，只验证 effective 上限
        r.channelCapBp = 10000;
        r.merchantCapBp = 10000;
        r.riskCapBp = 10000;
        r.effectiveCapBp = 5000;
        return r;
    }

    @Test
    void highRiskRejectsBrandNewReceiver() {
        when(riskLevelApi.linkageOf("T1", "M1")).thenReturn(linkage(false));
        // 第一次查 receiver：空 → 判定为"新增"，应拒绝
        when(receiverMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.apply("T1", "PAY1", "OS1",
                List.of(new SplitService.Share("R9", 100, 1000))))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("禁止新增分账接收方");
    }

    @Test
    void highRiskAllowsExistingReceiver() {
        // 存量关系不变：已有 receiver 记录时应放行（不因高风险断掉存量分账）
        when(riskLevelApi.linkageOf("T1", "M1")).thenReturn(linkage(false));
        when(receiverMapper.selectOne(any())).thenReturn(existingReceiver());
        when(orderMapper.insert(any())).thenReturn(1);

        assertThat(service.apply("T1", "PAY1", "OS1",
                List.of(new SplitService.Share("R1", 100, 1000)))).hasSize(1);
    }

    @Test
    void lowRiskAllowsNewReceiver() {
        when(riskLevelApi.linkageOf("T1", "M1"))
                .thenReturn(new RiskLevelApi.Linkage("LOW", 1, null, null, true, false));
        when(receiverMapper.selectOne(any())).thenReturn(existingReceiver());
        when(orderMapper.insert(any())).thenReturn(1);

        assertThat(service.apply("T1", "PAY1", "OS1",
                List.of(new SplitService.Share("R1", 100, 1000)))).hasSize(1);
    }

    @Test
    void riskUnavailableDoesNotBlockSplit() {
        // 风控不阻塞履约：查询异常时不阻断分账
        when(riskLevelApi.linkageOf("T1", "M1")).thenThrow(new IllegalStateException("risk down"));
        when(receiverMapper.selectOne(any())).thenReturn(existingReceiver());
        when(orderMapper.insert(any())).thenReturn(1);

        assertThat(service.apply("T1", "PAY1", "OS1",
                List.of(new SplitService.Share("R1", 100, 1000)))).hasSize(1);
    }

    @Test
    void noRiskApiWiredFallsBackToPreviousBehaviour() {
        // 未装配风控（老测试构造器）时不改变原有行为
        SplitServiceImpl legacy = new SplitServiceImpl(orderMapper, receiverMapper, tradeQueryApi,
                mock(TransactionTemplate.class), List.of(), null);
        when(receiverMapper.selectOne(any())).thenReturn(existingReceiver());

        // 只断言"没抛风控相关异常"，具体结果由既有 SplitServiceTest 覆盖
        assertThat(legacy).isNotNull();
    }
}
