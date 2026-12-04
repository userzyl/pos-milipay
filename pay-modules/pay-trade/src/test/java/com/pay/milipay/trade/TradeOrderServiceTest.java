package com.pay.milipay.trade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.attribution.AttributionSnapshotApi;
import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.contracts.route.RouteApi;
import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.trade.entity.IdempotencyRecordPO;
import com.pay.milipay.trade.entity.PayOrderPO;
import com.pay.milipay.trade.mapper.IdempotencyRecordMapper;
import com.pay.milipay.trade.mapper.OrderAttributionSnapshotMapper;
import com.pay.milipay.trade.mapper.PayOrderMapper;
import com.pay.milipay.trade.mapper.PayOrderTraceMapper;
import com.pay.milipay.trade.mapper.RouteDecisionLogMapper;
import com.pay.milipay.trade.service.TradeOrderService;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TradeOrderServiceTest {

    @Mock private PayOrderMapper orderMapper;
    @Mock private PayOrderTraceMapper traceMapper;
    @Mock private OrderAttributionSnapshotMapper attributionMapper;
    @Mock private RouteDecisionLogMapper routeLogMapper;
    @Mock private IdempotencyRecordMapper idempotencyMapper;
    @Mock private AppCredentialApi appCredentialApi;
    @Mock private MerchantQueryApi merchantQueryApi;
    @Mock private RiskApi riskApi;
    @Mock private RouteApi routeApi;
    @Mock private AttributionSnapshotApi attributionSnapshotApi;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private TransactionTemplate template;
    private ChannelAdapter adapter;
    private TradeOrderService service;

    @BeforeEach
    void setUp() {
        template = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> consumer =
                    inv.getArgument(0);
            consumer.accept(null);
            return null;
        }).when(template).executeWithoutResult(any());
        adapter = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.FAILED; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
            @Override public boolean ready() { return true; }
        };
        service = new TradeOrderService(orderMapper, traceMapper, attributionMapper, routeLogMapper,
                idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi, routeApi,
                attributionSnapshotApi, List.of(adapter), template, objectMapper, mock(org.springframework.beans.factory.ObjectProvider.class));
        when(appCredentialApi.find("APP1")).thenReturn(Optional.of(new AppCredentialApi.AppSnapshot(
                "APP1", "T0001", "M0001", "ACTIVE", "HMAC_SHA256", Set.of("127.0.0.1"))));
        when(merchantQueryApi.find("T0001", "M0001")).thenReturn(Optional.of(
                new MerchantQueryApi.MerchantSnapshot("M0001", "T0001", "SP1", "ACTIVE",
                        "INDIRECT", "5411", "LOW")));
        when(idempotencyMapper.selectOne(any())).thenReturn(null);
    }

    private TradeOrderService.CreateCommand command() {
        return new TradeOrderService.CreateCommand("APP1", "OUT1", "WXPAY", "NATIVE", "goods",
                1000L, null);
    }

    private void passRiskAndRoute() {
        when(riskApi.evaluate(any())).thenReturn(RiskApi.RiskDecision.pass(List.of()));
        when(routeApi.decide(any())).thenReturn(new RouteApi.RouteDecision(true, "S1", null,
                List.of(), List.of(), 100, 1));
        when(attributionSnapshotApi.resolve(any())).thenReturn(Optional.of(
                new AttributionSnapshotApi.Snapshot("T0001", "M0001", "APP1", "SP1", "SP2",
                        "WXPAY", "S1", "CV1", "RV1", 30, 0L, 500L, LocalDateTime.now())));
    }

    @Test
    void creates_order_snapshot_trace_and_decision_log_in_one_transaction() {
        passRiskAndRoute();
        java.util.concurrent.atomic.AtomicReference<PayOrderPO> stored = new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(inv -> { stored.set(inv.getArgument(0)); return 1; })
                .when(orderMapper).insert(any(PayOrderPO.class));
        when(orderMapper.selectOne(any())).thenAnswer(inv -> stored.get());

        TradeOrderService.OrderView view = service.create(command());

        assertThat(view.status()).isEqualTo("PAYING");
        assertThat(view.payNo()).startsWith("PAY");
        assertThat(view.fee()).isEqualTo(3); // 1000 * 30bp
        verify(attributionMapper).insert(any(com.pay.milipay.trade.entity.OrderAttributionSnapshotPO.class));
        verify(orderMapper).insert(any(com.pay.milipay.trade.entity.PayOrderPO.class));
        verify(traceMapper, org.mockito.Mockito.atLeast(2)).insert(any(com.pay.milipay.trade.entity.PayOrderTracePO.class));
        verify(routeLogMapper).insert(any(com.pay.milipay.trade.entity.RouteDecisionLogPO.class));
        ArgumentCaptor<PayOrderPO> captor = ArgumentCaptor.forClass(PayOrderPO.class);
        verify(orderMapper).insert(captor.capture());
        assertThat(captor.getValue().payNo).startsWith("PAY");
    }

    @Test
    void risk_reject_prevents_order_creation() {
        when(riskApi.evaluate(any())).thenReturn(RiskApi.RiskDecision.reject(List.of(), "BLACK_LIST"));

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("风控");
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.entity.PayOrderPO.class));
    }

    @Test
    void no_route_is_rejected() {
        when(riskApi.evaluate(any())).thenReturn(RiskApi.RiskDecision.pass(List.of()));
        when(routeApi.decide(any())).thenReturn(new RouteApi.RouteDecision(false, null, "NO_SOURCE",
                List.of(), List.of(), 0, 1));

        assertThatThrownBy(() -> service.create(command())).isInstanceOf(BizException.class);
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.entity.PayOrderPO.class));
    }

    @Test
    void same_key_same_params_returns_first_snapshot_without_new_order() {
        IdempotencyRecordPO record = new IdempotencyRecordPO();
        record.tenantId = "T0001";
        record.idempotencyKey = "OUT1";
        record.requestHash = TradeOrderService.requestHash(command());
        record.responseJson = "{\"payNo\":\"PAY_OLD\",\"status\":\"PAYING\"}";
        when(idempotencyMapper.selectOne(any())).thenReturn(record);

        TradeOrderService.OrderView view = service.create(command());

        assertThat(view.payNo()).isEqualTo("PAY_OLD");
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.entity.PayOrderPO.class));
    }

    @Test
    void same_key_different_params_is_rejected() {
        IdempotencyRecordPO record = new IdempotencyRecordPO();
        record.tenantId = "T0001";
        record.idempotencyKey = "OUT1";
        record.requestHash = "different";
        record.responseJson = "{}";
        when(idempotencyMapper.selectOne(any())).thenReturn(record);

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("幂等");
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.entity.PayOrderPO.class));
    }

    @Test
    void adapter_not_ready_fails_before_persisting() {
        passRiskAndRoute();
        ChannelAdapter notReady = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.FAILED; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
            @Override public boolean ready() { return false; }
        };
        TradeOrderService s = new TradeOrderService(orderMapper, traceMapper, attributionMapper,
                routeLogMapper, idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi,
                routeApi, attributionSnapshotApi, List.of(notReady), template, objectMapper, mock(org.springframework.beans.factory.ObjectProvider.class));

        assertThatThrownBy(() -> s.create(command())).isInstanceOf(BizException.class);
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.entity.PayOrderPO.class));
    }
}
