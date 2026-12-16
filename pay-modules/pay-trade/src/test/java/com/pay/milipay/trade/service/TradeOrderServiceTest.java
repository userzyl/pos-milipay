package com.pay.milipay.trade.service;

import com.pay.milipay.trade.*;
import com.pay.milipay.trade.service.*;
import com.pay.milipay.trade.repository.*;
import com.pay.milipay.trade.repository.model.*;

import com.pay.milipay.trade.service.impl.TradeOrderServiceImpl;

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
import com.pay.milipay.common.api.PageResult;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.attribution.AttributionSnapshotApi;
import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.contracts.route.RouteApi;
import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.trade.repository.model.IdempotencyRecordPO;
import com.pay.milipay.trade.repository.model.PayOrderPO;
import com.pay.milipay.trade.repository.IdempotencyRecordRepository;
import com.pay.milipay.trade.repository.OrderAttributionSnapshotRepository;
import com.pay.milipay.trade.repository.PayOrderRepository;
import com.pay.milipay.trade.repository.PayOrderTraceRepository;
import com.pay.milipay.trade.repository.RouteDecisionLogRepository;
import com.pay.milipay.trade.service.TradeOrderService;
import com.pay.milipay.trade.service.TradeOrderService.OrderView;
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

    @Mock private PayOrderRepository orderMapper;
    @Mock private PayOrderTraceRepository traceMapper;
    @Mock private OrderAttributionSnapshotRepository attributionMapper;
    @Mock private RouteDecisionLogRepository routeLogMapper;
    @Mock private IdempotencyRecordRepository idempotencyMapper;
    @Mock private AppCredentialApi appCredentialApi;
    @Mock private MerchantQueryApi merchantQueryApi;
    @Mock private RiskApi riskApi;
    @Mock private RouteApi routeApi;
    @Mock private AttributionSnapshotApi attributionSnapshotApi;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.notify.NotifyApi> notifyProvider;
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.GovernApi> governProvider;
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.limit.LimitPolicyApi> limitProvider;
    private TransactionTemplate template;
    private ChannelAdapter adapter;
    private final java.util.concurrent.atomic.AtomicReference<ChannelState> wxQuery =
            new java.util.concurrent.atomic.AtomicReference<>(ChannelState.PROCESSING);
    private final java.util.concurrent.atomic.AtomicReference<ChannelState> wxClose =
            new java.util.concurrent.atomic.AtomicReference<>(ChannelState.PROCESSING);
    private final java.util.concurrent.atomic.AtomicReference<Long> wxOrderAmount =
            new java.util.concurrent.atomic.AtomicReference<>(1000L);
    private final java.util.concurrent.atomic.AtomicReference<Long> wxPayerAmount =
            new java.util.concurrent.atomic.AtomicReference<>(null);
    private AbnormalPoolService abnormalPoolService;
    private final java.util.concurrent.atomic.AtomicBoolean inTransaction =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private TradeOrderService service;

    @BeforeEach
    void setUp() {
        template = mock(TransactionTemplate.class);
        abnormalPoolService = mock(AbnormalPoolService.class);
        when(orderMapper.update(any(), any())).thenReturn(1);
        doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> consumer =
                    inv.getArgument(0);
            inTransaction.set(true);
            try {
                consumer.accept(null);
            } finally {
                inTransaction.set(false);
            }
            return null;
        }).when(template).executeWithoutResult(any());
        adapter = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState query(QueryCommand command) { return wxQuery.get(); }
            @Override public QueryResult queryWithResult(QueryCommand command) {
                return new QueryResult(wxQuery.get(), wxOrderAmount.get(), wxPayerAmount.get(),
                        null, wxQuery.get().name());
            }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.FAILED; }
            @Override public ChannelState close(CloseCommand command) { return wxClose.get(); }
            @Override public boolean ready() { return true; }
        };
        ChannelAdapter alipay = new ChannelAdapter() {
            @Override public String channelCode() { return "ALIPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.FAILED; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
            @Override public boolean ready() { return true; }
        };
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.notify.NotifyApi> notify =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        notifyProvider = notify;
        com.pay.milipay.contracts.govern.GovernApi governApi =
                mock(com.pay.milipay.contracts.govern.GovernApi.class);
        when(governApi.platformSingleLimitFen()).thenReturn(java.util.OptionalLong.of(1_000_000L));
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.GovernApi> govern =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(govern.getIfAvailable()).thenReturn(governApi);
        governProvider = govern;
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.limit.LimitPolicyApi> limit =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        limitProvider = limit;
        service = new TradeOrderServiceImpl(orderMapper, traceMapper, attributionMapper, routeLogMapper,
                idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi, routeApi,
                attributionSnapshotApi, List.of(adapter, alipay), template, objectMapper,
                notifyProvider, governProvider, limitProvider, abnormalPoolService);
        when(appCredentialApi.find("APP1")).thenReturn(Optional.of(new AppCredentialApi.AppSnapshot(
                "APP1", "T0001", "M0001", "ACTIVE", "HMAC_SHA256", Set.of("127.0.0.1"))));
        when(merchantQueryApi.find("T0001", "M0001")).thenReturn(Optional.of(
                new MerchantQueryApi.MerchantSnapshot("M0001", "T0001", "SP1", "ACTIVE",
                        "INDIRECT", "5411", "LOW", "REPORTED")));
        when(idempotencyMapper.selectOne(any())).thenReturn(null);
    }

    private TradeOrderService.CreateCommand command() {
        return new TradeOrderService.CreateCommand("APP1", "OUT1", "WXPAY", "NATIVE", "goods",
                1000L, null);
    }

    private void passRiskAndRoute() {
        when(riskApi.evaluate(any())).thenReturn(RiskApi.RiskDecision.pass(List.of()));
        when(routeApi.decide(any())).thenReturn(new RouteApi.RouteDecision(true, "S1", "WXPAY", null,
                List.of(), List.of(), 100, 1, "SP1"));
        when(attributionSnapshotApi.resolve(any())).thenReturn(Optional.of(
                new AttributionSnapshotApi.Snapshot("T0001", "M0001", "APP1", "SP1", "SP1",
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
        verify(attributionMapper).insert(any(com.pay.milipay.trade.repository.model.OrderAttributionSnapshotPO.class));
        verify(orderMapper).insert(any(com.pay.milipay.trade.repository.model.PayOrderPO.class));
        verify(traceMapper, org.mockito.Mockito.atLeast(2)).insert(any(com.pay.milipay.trade.repository.model.PayOrderTracePO.class));
        verify(routeLogMapper).insert(any(com.pay.milipay.trade.repository.model.RouteDecisionLogPO.class));
        ArgumentCaptor<PayOrderPO> captor = ArgumentCaptor.forClass(PayOrderPO.class);
        verify(orderMapper).insert(captor.capture());
        assertThat(captor.getValue().payNo).startsWith("PAY");
    }

    /** S02：决策日志补可解释三要素——规则版本、权重版本、成本快照（bp），旧字段不动。 */
    @Test
    void decision_log_carries_rule_weight_versions_and_cost_snapshot() {
        when(riskApi.evaluate(any())).thenReturn(RiskApi.RiskDecision.pass(List.of()));
        when(routeApi.decide(any())).thenReturn(new RouteApi.RouteDecision(true, "S1", "WXPAY",
                null, List.of(), List.of(), 100, 1, "SP1", "V2", "W1", 25));
        when(attributionSnapshotApi.resolve(any())).thenReturn(Optional.of(
                new AttributionSnapshotApi.Snapshot("T0001", "M0001", "APP1", "SP1", "SP1",
                        "WXPAY", "S1", "CV1", "RV1", 30, 0L, 500L, LocalDateTime.now())));

        service.create(command());

        ArgumentCaptor<com.pay.milipay.trade.repository.model.RouteDecisionLogPO> logCaptor =
                ArgumentCaptor.forClass(com.pay.milipay.trade.repository.model.RouteDecisionLogPO.class);
        verify(routeLogMapper).insert(logCaptor.capture());
        assertThat(logCaptor.getValue().ruleVersion).isEqualTo("V2");
        assertThat(logCaptor.getValue().weightVersion).isEqualTo("W1");
        assertThat(logCaptor.getValue().costSnapshot).isEqualTo(25L);
        // 旧字段保持既有行为
        assertThat(logCaptor.getValue().finalSourceNo).isEqualTo("S1");
        assertThat(logCaptor.getValue().payNo).startsWith("PAY");
    }

    @Test
    void suspended_service_provider_rejects_create() {
        when(merchantQueryApi.spStatus("SP1")).thenReturn(Optional.of("DISABLED"));

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("服务商已停用");
    }

    @Test
    void expired_qualification_rejects_create() {
        // 39 号清单遗留 4（§6.12.3 过期处置）：存在过期资质 → 限制新增交易（§9.1 #9 同段）
        when(merchantQueryApi.hasExpiredQualification("T0001", "M0001")).thenReturn(true);

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("存在过期资质，限制新增交易");
        // 拒绝发生在路由/落单之前：未写任何订单
        verify(orderMapper, org.mockito.Mockito.never()).insert(any(PayOrderPO.class));
    }

    @Test
    void sync_success_sets_paid_amount_for_refund_base() {        passRiskAndRoute();
        ChannelAdapter successAdapter = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.FAILED; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
            @Override public boolean ready() { return true; }
            @Override public PayResult payWithResult(PayCommand command) {
                return new PayResult(ChannelState.SUCCESS, java.util.Map.of(), null,
                        command.amountFen(), command.amountFen());
            }
        };
        TradeOrderService s = new TradeOrderServiceImpl(orderMapper, traceMapper, attributionMapper,
                routeLogMapper, idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi, routeApi,
                attributionSnapshotApi, List.of(successAdapter), template, objectMapper,
                notifyProvider, governProvider, limitProvider, mock(AbnormalPoolService.class));
        java.util.concurrent.atomic.AtomicReference<PayOrderPO> stored = new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(inv -> { stored.set(inv.getArgument(0)); return 1; })
                .when(orderMapper).insert(any(PayOrderPO.class));
        when(orderMapper.selectOne(any())).thenAnswer(inv -> stored.get());

        TradeOrderService.OrderView view = s.create(command());

        assertThat(view.status()).isEqualTo("SUCCESS");
        ArgumentCaptor<PayOrderPO> captor = ArgumentCaptor.forClass(PayOrderPO.class);
        verify(orderMapper, org.mockito.Mockito.atLeastOnce()).update(captor.capture(), any());
        // V-15：同步成功路径也必须落库实付金额。
        assertThat(captor.getValue().paidAmount).isEqualTo(1000L);
    }

    /**
     * F03 P2（37 号报告 §5 F03）：同步（create 付款码）路径金额校验——
     * 下单 10000、渠道回传 orderAmountFen=9900 时不得收敛成功：
     * 状态保持 INIT、进 AMOUNT_MISMATCH 异常池（带渠道金额 9900）、不落 paidAmount。
     */
    @Test
    void sync_create_amount_mismatch_opens_pool_and_stays_init() {
        passRiskAndRoute();
        ChannelAdapter mismatchAdapter = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.FAILED; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
            @Override public boolean ready() { return true; }
            @Override public PayResult payWithResult(PayCommand command) {
                // 渠道回传订单金额 9900 ≠ 下单 10000（付款码同步受理即返回成功）。
                return new PayResult(ChannelState.SUCCESS, java.util.Map.of(), "CH1",
                        9900L, 9900L);
            }
        };
        TradeOrderService s = new TradeOrderServiceImpl(orderMapper, traceMapper, attributionMapper,
                routeLogMapper, idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi,
                routeApi, attributionSnapshotApi, List.of(mismatchAdapter), template, objectMapper,
                notifyProvider, governProvider, limitProvider, abnormalPoolService);
        java.util.concurrent.atomic.AtomicReference<PayOrderPO> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(inv -> { stored.set(inv.getArgument(0)); return 1; })
                .when(orderMapper).insert(any(PayOrderPO.class));
        when(orderMapper.selectOne(any())).thenAnswer(inv -> stored.get());

        TradeOrderService.OrderView view = s.create(new TradeOrderService.CreateCommand(
                "APP1", "OUT1", "WXPAY", "BARCODE", "goods", 10000L, null));

        assertThat(view.status()).isEqualTo("INIT");
        assertThat(view.paidAmount()).isNull();
        verify(abnormalPoolService).open(any(String.class), org.mockito.Mockito.eq("T0001"),
                org.mockito.Mockito.eq("AMOUNT_MISMATCH"), org.mockito.Mockito.eq(9900L));
        // 状态未收敛：订单不落 SUCCESS/paidAmount（update 不发生）
        verify(orderMapper, never()).update(any(), any());
        assertThat(stored.get().status).isEqualTo("INIT");
    }

    @Test
    void create_reserves_selected_source_capacity() {
        passRiskAndRoute();
        java.util.concurrent.atomic.AtomicReference<PayOrderPO> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(inv -> { stored.set(inv.getArgument(0)); return 1; })
                .when(orderMapper).insert(any(PayOrderPO.class));
        when(orderMapper.selectOne(any())).thenAnswer(inv -> stored.get());
        com.pay.milipay.contracts.channel.CapacityReservationApi capacity =
                mock(com.pay.milipay.contracts.channel.CapacityReservationApi.class);
        when(capacity.reserve("S1", 1000L, 1800L)).thenReturn(true);
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "capacityReservationApi", capacity);

        service.create(command());

        verify(capacity).reserve("S1", 1000L, 1800L);
    }

    @Test
    void order_event_is_published_inside_business_transaction() {        passRiskAndRoute();
        ChannelAdapter successAdapter = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.FAILED; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
            @Override public boolean ready() { return true; }
            @Override public PayResult payWithResult(PayCommand command) {
                return new PayResult(ChannelState.SUCCESS, java.util.Map.of(), null,
                        command.amountFen(), command.amountFen());
            }
        };
        com.pay.milipay.contracts.notify.NotifyApi notifyApi =
                mock(com.pay.milipay.contracts.notify.NotifyApi.class);
        when(notifyProvider.getIfAvailable()).thenReturn(notifyApi);
        java.util.concurrent.atomic.AtomicBoolean publishedInTx =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        doAnswer(inv -> {
            publishedInTx.set(inTransaction.get());
            return "MSG1";
        }).when(notifyApi).publish(any());

        TradeOrderService s = new TradeOrderServiceImpl(orderMapper, traceMapper, attributionMapper,
                routeLogMapper, idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi, routeApi,
                attributionSnapshotApi, List.of(successAdapter), template, objectMapper,
                notifyProvider, governProvider, limitProvider, mock(AbnormalPoolService.class));
        java.util.concurrent.atomic.AtomicReference<PayOrderPO> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(inv -> { stored.set(inv.getArgument(0)); return 1; })
                .when(orderMapper).insert(any(PayOrderPO.class));
        when(orderMapper.selectOne(any())).thenAnswer(inv -> stored.get());

        s.create(command());

        assertThat(publishedInTx).isTrue();
        verify(notifyApi).publish(any());
    }

    @Test
    void selected_channel_from_route_is_used_not_request_channel() {
        when(riskApi.evaluate(any())).thenReturn(RiskApi.RiskDecision.pass(List.of()));
        when(routeApi.decide(any())).thenReturn(new RouteApi.RouteDecision(true, "S1", "ALIPAY", null,
                List.of(), List.of(), 100, 1, "SP1"));
        when(attributionSnapshotApi.resolve(any())).thenReturn(Optional.of(
                new AttributionSnapshotApi.Snapshot("T0001", "M0001", "APP1", "SP1", "SP1",
                        "ALIPAY", "S1", "CV1", "RV1", 30, 0L, 500L, LocalDateTime.now())));
        java.util.concurrent.atomic.AtomicReference<PayOrderPO> stored = new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(inv -> { stored.set(inv.getArgument(0)); return 1; })
                .when(orderMapper).insert(any(PayOrderPO.class));
        when(orderMapper.selectOne(any())).thenAnswer(inv -> stored.get());

        // 请求写 WXPAY，但路由选中 ALIPAY 的号源 → 必须走 ALIPAY 适配器并回填渠道
        TradeOrderService.OrderView view = service.create(command());

        assertThat(view.channelCode()).isEqualTo("ALIPAY");
    }

    @Test
    void attribution_channel_must_match_routed_channel() {
        when(riskApi.evaluate(any())).thenReturn(RiskApi.RiskDecision.pass(List.of()));
        when(routeApi.decide(any())).thenReturn(new RouteApi.RouteDecision(true, "S1", "WXPAY", null,
                List.of(), List.of(), 100, 1, "SP1"));
        when(attributionSnapshotApi.resolve(any())).thenReturn(Optional.of(
                new AttributionSnapshotApi.Snapshot("T0001", "M0001", "APP1", "SP1", "SP2",
                        "ALIPAY", "S1", "CV1", "RV1", 30, 0L, 500L, LocalDateTime.now())));

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不一致");
        verify(orderMapper, never()).insert(any(PayOrderPO.class));
    }

    /**
     * §9.1 顺序收尾：风控 #12 位于路由/归属/场景开通之后（原先在路由之前属于顺序颠倒）。
     * 语义保持：风险拒绝仍然拒绝、仍不落单，只是与"场景未开通/归属不一致"等更早出口的
     * 优先级按主文档固定顺序排列。原用例未桩路由/归属，按新顺序补齐桩后断言不变。
     */
    @Test
    void risk_reject_prevents_order_creation() {
        when(routeApi.decide(any())).thenReturn(new RouteApi.RouteDecision(true, "S1", "WXPAY", null,
                List.of(), List.of(), 100, 1, "SP1"));
        when(attributionSnapshotApi.resolve(any())).thenReturn(Optional.of(
                new AttributionSnapshotApi.Snapshot("T0001", "M0001", "APP1", "SP1", "SP1",
                        "WXPAY", "S1", "CV1", "RV1", 30, 0L, 500L, LocalDateTime.now())));
        when(riskApi.evaluate(any())).thenReturn(RiskApi.RiskDecision.reject(List.of(), "BLACK_LIST"));

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("风控");
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.repository.model.PayOrderPO.class));
    }

    /** §9.1 #7→#12：路由与归属快照解析必须发生在风控评估之前（顺序固定，不可调）。 */
    @Test
    void risk_is_evaluated_after_route_and_attribution() {
        passRiskAndRoute();
        java.util.concurrent.atomic.AtomicReference<PayOrderPO> stored = new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(inv -> { stored.set(inv.getArgument(0)); return 1; })
                .when(orderMapper).insert(any(PayOrderPO.class));
        when(orderMapper.selectOne(any())).thenAnswer(inv -> stored.get());
        when(orderMapper.selectList(any())).thenReturn(List.of());

        service.create(command());

        org.mockito.InOrder inOrder = org.mockito.Mockito.inOrder(routeApi,
                attributionSnapshotApi, riskApi);
        inOrder.verify(routeApi).decide(any());
        inOrder.verify(attributionSnapshotApi).resolve(any());
        inOrder.verify(riskApi).evaluate(any());
    }

    /** §9.1 #6：平台单笔上限在幂等之后、商户资料/报备/限额/风控之前。 */
    @Test
    void platform_single_limit_is_checked_after_idempotency_before_route() {
        com.pay.milipay.contracts.govern.GovernApi smallLimit =
                mock(com.pay.milipay.contracts.govern.GovernApi.class);
        when(smallLimit.platformSingleLimitFen()).thenReturn(java.util.OptionalLong.of(100L));
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.GovernApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(smallLimit);
        TradeOrderService s = new TradeOrderServiceImpl(orderMapper, traceMapper, attributionMapper,
                routeLogMapper, idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi,
                routeApi, attributionSnapshotApi, List.of(adapter), template, objectMapper,
                notifyProvider, provider, limitProvider, mock(AbnormalPoolService.class));

        assertThatThrownBy(() -> s.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("平台单笔上限");
        // 早于路由/风控：两者都不应被调用
        verify(routeApi, never()).decide(any());
        verify(riskApi, never()).evaluate(any());
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.repository.model.PayOrderPO.class));

        // §9.1 #6 在 #9 之前：商户资料不完整 + 超平台单笔上限 → 先报"平台单笔上限"
        when(merchantQueryApi.find("T0001", "M0001")).thenReturn(Optional.of(
                new MerchantQueryApi.MerchantSnapshot("M0001", "T0001", "SP1", "ACTIVE",
                        "INDIRECT", "", "", "REPORTED")));
        assertThatThrownBy(() -> s.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("平台单笔上限");
    }

    @Test
    void no_route_is_rejected() {
        when(riskApi.evaluate(any())).thenReturn(RiskApi.RiskDecision.pass(List.of()));
        when(routeApi.decide(any())).thenReturn(new RouteApi.RouteDecision(false, null, null, "NO_SOURCE",
                List.of(), List.of(), 0, 1, null));

        assertThatThrownBy(() -> service.create(command())).isInstanceOf(BizException.class);
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.repository.model.PayOrderPO.class));
    }

    /** §8.3 四分因：路由聚合 reason 必须映射为分立错误码，不得统一 NO_ROUTE。 */
    @Test
    void route_four_way_factors_map_to_distinct_error_codes() {
        when(riskApi.evaluate(any())).thenReturn(RiskApi.RiskDecision.pass(List.of()));
        List<String[]> cases = List.of(
                new String[]{"ALL_CHANNEL_UNAVAILABLE", "10500004"},
                new String[]{"ALL_QUOTA_EXHAUSTED", "10500005"},
                new String[]{"ALL_SCENE_NOT_OPEN", "10500006"},
                new String[]{"MCH_NOT_BOUND", "10200006"},
                // 未映射的聚合原因（如权重全 0）保持 NO_ROUTE
                new String[]{"ALL_WEIGHT_ZERO", "10500003"});
        for (String[] c : cases) {
            when(routeApi.decide(any())).thenReturn(new RouteApi.RouteDecision(false, null, null,
                    c[0], List.of(), List.of(), 0, 1, null));
            assertThatThrownBy(() -> service.create(command()))
                    .isInstanceOf(BizException.class)
                    .hasMessageContaining("路由不可用: " + c[0])
                    .extracting(e -> ((BizException) e).errorCode().code())
                    .isEqualTo(c[1]);
            verify(orderMapper, never()).insert(any(com.pay.milipay.trade.repository.model.PayOrderPO.class));
        }
    }

    /** B-D-21：商户层限额与平台单笔上限分立错误码（10200020 vs 10100003）。 */
    @Test
    void merchant_limit_exceeded_uses_dedicated_code() {
        when(merchantQueryApi.limits("T0001", "M0001")).thenReturn(Optional.of(
                new MerchantQueryApi.LimitSnapshot(500L, null, null)));

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("商户单笔限额")
                .extracting(e -> ((BizException) e).errorCode().code())
                .isEqualTo("10200020");
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.repository.model.PayOrderPO.class));

        // 商户日限额同样走 10200020（监管/渠道层仍为 AMOUNT_EXCEEDED）
        when(merchantQueryApi.limits("T0001", "M0001")).thenReturn(Optional.of(
                new MerchantQueryApi.LimitSnapshot(null, 500L, null)));
        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("商户日限额")
                .extracting(e -> ((BizException) e).errorCode().code())
                .isEqualTo("10200020");
    }

    @Test
    void same_key_same_params_returns_first_snapshot_without_new_order() {
        IdempotencyRecordPO record = new IdempotencyRecordPO();
        record.tenantId = "T0001";
        record.idempotencyKey = "OUT1";
        record.requestHash = TradeOrderServiceImpl.requestHash(command());
        record.responseJson = "{\"payNo\":\"PAY_OLD\",\"status\":\"PAYING\"}";
        when(idempotencyMapper.selectOne(any())).thenReturn(record);

        TradeOrderService.OrderView view = service.create(command());

        assertThat(view.payNo()).isEqualTo("PAY_OLD");
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.repository.model.PayOrderPO.class));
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
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.repository.model.PayOrderPO.class));
    }

    @Test
    void idempotent_retry_is_not_rejected_by_platform_single_limit() {
        IdempotencyRecordPO record = new IdempotencyRecordPO();
        record.tenantId = "T0001";
        record.idempotencyKey = "OUT1";
        record.requestHash = TradeOrderServiceImpl.requestHash(command());
        record.responseJson = "{\"payNo\":\"PAY_OLD\",\"status\":\"PAYING\"}";
        when(idempotencyMapper.selectOne(any())).thenReturn(record);
        com.pay.milipay.contracts.govern.GovernApi smallLimit =
                mock(com.pay.milipay.contracts.govern.GovernApi.class);
        when(smallLimit.platformSingleLimitFen()).thenReturn(java.util.OptionalLong.of(100L));
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.GovernApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(smallLimit);
        TradeOrderService s = new TradeOrderServiceImpl(orderMapper, traceMapper, attributionMapper,
                routeLogMapper, idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi,
                routeApi, attributionSnapshotApi, List.of(adapter), template, objectMapper,
                notifyProvider, provider, limitProvider, mock(AbnormalPoolService.class));

        TradeOrderService.OrderView view = s.create(command());

        assertThat(view.payNo()).isEqualTo("PAY_OLD");
    }

    @Test
    void paying_orders_are_counted_in_daily_limit() {
        when(merchantQueryApi.limits("T0001", "M0001")).thenReturn(Optional.of(
                new MerchantQueryApi.LimitSnapshot(null, 1000L, null)));
        PayOrderPO paying = new PayOrderPO();
        paying.amount = 900L;
        when(orderMapper.selectList(any())).thenReturn(List.of(paying));

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("日限额");
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.repository.model.PayOrderPO.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void channel_daily_limit_usage_is_narrowed_by_channel_code() {
        passRiskAndRoute();
        com.pay.milipay.contracts.limit.LimitPolicyApi limitApi =
                mock(com.pay.milipay.contracts.limit.LimitPolicyApi.class);
        when(limitApi.regulatorLimits()).thenReturn(Optional.empty());
        when(limitApi.channelLimits("WXPAY")).thenReturn(Optional.of(
                new com.pay.milipay.contracts.limit.LimitPolicyApi.Limits(null, 100_000L, null)));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.limit.LimitPolicyApi>
                provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(limitApi);
        TradeOrderService s = new TradeOrderServiceImpl(orderMapper, traceMapper, attributionMapper,
                routeLogMapper, idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi,
                routeApi, attributionSnapshotApi, List.of(adapter), template, objectMapper,
                notifyProvider, governProvider, provider, mock(AbnormalPoolService.class));
        when(orderMapper.selectList(any())).thenReturn(List.of());

        s.create(command());

        ArgumentCaptor<com.pay.milipay.trade.repository.Query> captor =
                ArgumentCaptor.forClass(com.pay.milipay.trade.repository.Query.class);
        verify(orderMapper).selectList(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("channel_code");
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
        TradeOrderService s = new TradeOrderServiceImpl(orderMapper, traceMapper, attributionMapper,
                routeLogMapper, idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi,
                routeApi, attributionSnapshotApi, List.of(notReady), template, objectMapper,
                notifyProvider, governProvider, limitProvider, mock(AbnormalPoolService.class));

        assertThatThrownBy(() -> s.create(command())).isInstanceOf(BizException.class);
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.repository.model.PayOrderPO.class));
    }

    @Test
    void page_rejects_blank_tenant_fail_closed() {
        assertThatThrownBy(() -> service.page(" ", null, null, "M1", null, 1, 20))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10100001"));
        verify(orderMapper, never()).selectList(any());
    }

    @Test
    void close_unknown_channel_state_is_rejected_without_update() {
        PayOrderPO po = new PayOrderPO();
        po.tenantId = "T0001";
        po.payNo = "PAY1";
        po.channelCode = "WXPAY";
        po.status = "PAYING";
        po.amount = 1000L;
        when(orderMapper.selectOne(any())).thenReturn(po);

        assertThatThrownBy(() -> service.close("T0001", "PAY1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("禁止关单");
        verify(orderMapper, never()).update(any(), any());
    }

    @Test
    void close_after_channel_confirms_unpaid_closes_order_and_writes_trace() {
        PayOrderPO po = closingOrder("PAYING");
        when(orderMapper.selectOne(any())).thenReturn(po);
        when(orderMapper.update(any(), any())).thenReturn(1);
        wxQuery.set(ChannelState.FAILED);
        wxClose.set(ChannelState.SUCCESS);

        TradeOrderService.OrderView view = service.close("T0001", "PAY1");

        assertThat(view.status()).isEqualTo("CLOSED");
        assertThat(po.closedAt).isNotNull();
        verify(orderMapper).update(org.mockito.ArgumentMatchers.eq(po), any());
        verify(traceMapper).insert(any(PayOrderTracePO.class));
    }

    @Test
    void close_does_not_overwrite_success_set_by_concurrent_callback() {
        PayOrderPO paying = closingOrder("PAYING");
        PayOrderPO paid = closingOrder("SUCCESS");
        // 第一次用于前置校验，第二次是事务内 FOR UPDATE 复核：期间回调已把单改成 SUCCESS。
        when(orderMapper.selectOne(any())).thenReturn(paying, paid);
        wxQuery.set(ChannelState.FAILED);
        wxClose.set(ChannelState.SUCCESS);

        assertThatThrownBy(() -> service.close("T0001", "PAY1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("关单时订单状态已变化");
        verify(orderMapper, never()).update(any(), any());
        verify(traceMapper, never()).insert(any(PayOrderTracePO.class));
    }

    private PayOrderPO closingOrder(String status) {
        PayOrderPO po = new PayOrderPO();
        po.tenantId = "T0001";
        po.payNo = "PAY1";
        po.channelCode = "WXPAY";
        po.channelOrderNo = "CH1";
        po.amount = 1000L;
        po.status = status;
        po.createdAt = LocalDateTime.now().minusMinutes(10);
        return po;
    }

    @Test
    void query_pending_unknown_state_keeps_order_paying() {
        PayOrderPO po = pendingOrder();
        when(orderMapper.selectList(any())).thenReturn(List.of(po));

        int converged = service.queryPending(LocalDateTime.now().minusMinutes(30));

        assertThat(converged).isZero();
        assertThat(po.status).isEqualTo("PAYING");
        verify(orderMapper, never()).update(any(), any());
    }

    @Test
    void query_pending_converges_when_channel_reports_success() {
        wxQuery.set(ChannelState.SUCCESS);
        PayOrderPO po = pendingOrder();
        when(orderMapper.selectList(any())).thenReturn(List.of(po));
        when(orderMapper.selectOne(any())).thenReturn(po);

        int converged = service.queryPending(LocalDateTime.now().minusMinutes(30));

        assertThat(converged).isEqualTo(1);
        assertThat(po.status).isEqualTo("SUCCESS");
        assertThat(po.paidAmount).isEqualTo(1000L);
        verify(orderMapper).update(org.mockito.ArgumentMatchers.eq(po), any());
    }

    @Test
    void query_amount_mismatch_keeps_status_and_opens_abnormal_pool() {
        wxQuery.set(ChannelState.SUCCESS);
        wxOrderAmount.set(9900L);
        PayOrderPO po = pendingOrder();
        when(orderMapper.selectList(any())).thenReturn(List.of(po));
        when(orderMapper.selectOne(any())).thenReturn(po);

        int converged = service.queryPending(LocalDateTime.now().minusMinutes(30));

        assertThat(converged).isZero();
        assertThat(po.status).isEqualTo("PAYING");
        verify(abnormalPoolService).open("PAY1", "T0001", "AMOUNT_MISMATCH", 9900L);
        verify(orderMapper, never()).update(any(), any());
    }

    @Test
    void query_missing_amount_does_not_converge_outside_simulation() {
        wxQuery.set(ChannelState.SUCCESS);
        wxOrderAmount.set(null);
        PayOrderPO po = pendingOrder();
        when(orderMapper.selectList(any())).thenReturn(List.of(po));
        when(orderMapper.selectOne(any())).thenReturn(po);

        int converged = service.queryPending(LocalDateTime.now().minusMinutes(30));

        assertThat(converged).isZero();
        assertThat(po.status).isEqualTo("PAYING");
        // F03：渠道未回传金额（非仿真）只记日志等回调，不误判为金额不符（09 §7.3）。
        verify(abnormalPoolService, never()).open(any(), any(), any(), any());
    }

    @Test
    void query_success_records_channel_payer_amount() {
        wxQuery.set(ChannelState.SUCCESS);
        wxOrderAmount.set(1000L);
        wxPayerAmount.set(900L);
        PayOrderPO po = pendingOrder();
        when(orderMapper.selectList(any())).thenReturn(List.of(po));
        when(orderMapper.selectOne(any())).thenReturn(po);

        int converged = service.queryPending(LocalDateTime.now().minusMinutes(30));

        assertThat(converged).isEqualTo(1);
        assertThat(po.status).isEqualTo("SUCCESS");
        assertThat(po.paidAmount).isEqualTo(900L);
    }

    private PayOrderPO pendingOrder() {        PayOrderPO po = new PayOrderPO();
        po.tenantId = "T0001";
        po.payNo = "PAY1";
        po.outTradeNo = "OUT1";
        po.mchNo = "M1";
        po.appId = "APP1";
        po.scene = "NATIVE";
        po.amount = 1000L;
        po.channelCode = "WXPAY";
        po.status = "PAYING";
        po.createdAt = LocalDateTime.now().minusHours(1);
        return po;
    }

    @Test
    void mch_channel_not_reported_is_rejected() {
        when(merchantQueryApi.find("T0001", "M0001")).thenReturn(Optional.of(
                new MerchantQueryApi.MerchantSnapshot("M0001", "T0001", "SP1", "ACTIVE",
                        "INDIRECT", "5411", "LOW", "PENDING")));

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("报备");
        verify(orderMapper, never()).insert(any(com.pay.milipay.trade.repository.model.PayOrderPO.class));
    }

    /**
     * M04：发给渠道的 notify_url 必须由平台生成并带号源，商户请求里的地址被忽略。
     */
    @Test
    void channelGetsPlatformCallbackUrlNotMerchantSupplied() {
        passRiskAndRoute();
        when(orderMapper.selectList(any())).thenReturn(List.of());
        java.util.concurrent.atomic.AtomicReference<ChannelAdapter.PayCommand> captured =
                new java.util.concurrent.atomic.AtomicReference<>();
        ChannelAdapter captureAdapter = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.FAILED; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
            @Override public PayResult payWithResult(PayCommand command) {
                captured.set(command);
                return PayResult.of(ChannelState.PROCESSING);
            }
        };
        TradeOrderService s = new TradeOrderServiceImpl(orderMapper, traceMapper, attributionMapper,
                routeLogMapper, idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi,
                routeApi, attributionSnapshotApi, List.of(captureAdapter), template, objectMapper,
                notifyProvider, governProvider, limitProvider, mock(AbnormalPoolService.class));

        s.create(new TradeOrderService.CreateCommand("APP1", "OUT1", "WXPAY", "NATIVE",
                "goods", 1000L, "https://evil.example/callback"));

        assertThat(captured.get().notifyUrl()).isEqualTo("/v1/callback/wxpay/S1");
    }

    // ------------------------------------------------------------------
    // P1-2：幂等命中短路在 F08/F14 等状态校验之前（§9.2 层，校验只针对新落单）
    // ------------------------------------------------------------------

    @Test
    void idempotentHitSkipsSpSuspendAndReportGate() {
        // 服务商已停用 + 商户未报备：新落单必然被拒；幂等命中必须直接返回快照
        when(merchantQueryApi.spStatus("SP1")).thenReturn(Optional.of("DISABLED"));
        when(merchantQueryApi.find("T0001", "M0001")).thenReturn(Optional.of(
                new MerchantQueryApi.MerchantSnapshot("M0001", "T0001", "SP1", "ACTIVE",
                        "INDIRECT", "5411", "LOW", "PENDING")));
        IdempotencyRecordPO record = new IdempotencyRecordPO();
        record.tenantId = "T0001";
        record.mchNo = "M0001";
        record.idempotencyKey = "OUT1";
        record.requestHash = TradeOrderServiceImpl.requestHash(command());
        record.responseJson = "{\"payNo\":\"PAY_OLD\",\"status\":\"PAYING\"}";
        when(idempotencyMapper.selectOne(any())).thenReturn(record);

        TradeOrderService.OrderView view = service.create(command());

        assertThat(view.payNo()).isEqualTo("PAY_OLD");
        verify(orderMapper, never()).insert(any(PayOrderPO.class));
    }

    // ------------------------------------------------------------------
    // P1-7：下单闸门"台账为准"——台账存在（含 FROZEN/REVOKED）以台账状态为准，
    // 不再回退 mch_profile；台账完全无记录才回退。
    // ------------------------------------------------------------------

    @Test
    void frozenLedgerRejectsCreateEvenWhenProfileReported() {
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi =
                mock(com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.class);
        // 巡检置 FROZEN 的台账行（findLatestMapping 不限状态），mch_profile 仍是 REPORTED：
        // 旧口径（hasActiveMapping=false → 回退 REPORTED）会放行，新口径必须拒绝
        when(mappingApi.findLatestMapping("T0001", "M0001", "WXPAY", null)).thenReturn(Optional.of(
                new com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.MappingSnapshot(
                        "T0001", "M0001", "SP1", "WXPAY", "S1", "2000123", null, null,
                        "REPORTED", null, Set.of(), null, "VALID", null, null, null)));
        when(mappingApi.hasActiveMapping("T0001", "M0001", "WXPAY")).thenReturn(false);
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "channelMerchantMappingApi", mappingApi);

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("报备未完成");
        verify(orderMapper, never()).insert(any(PayOrderPO.class));
    }

    @Test
    void noLedgerRecordFallsBackToProfileReported() {
        passRiskAndRoute();
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi =
                mock(com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.class);
        // 台账完全无记录（未迁移存量）→ 过渡期回退 mch_profile.report_status=REPORTED → 放行
        when(mappingApi.findLatestMapping(org.mockito.ArgumentMatchers.eq("T0001"),
                org.mockito.ArgumentMatchers.eq("M0001"),
                org.mockito.ArgumentMatchers.eq("WXPAY"), org.mockito.ArgumentMatchers.isNull()))
                .thenReturn(Optional.empty());
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "channelMerchantMappingApi", mappingApi);
        java.util.concurrent.atomic.AtomicReference<PayOrderPO> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(inv -> { stored.set(inv.getArgument(0)); return 1; })
                .when(orderMapper).insert(any(PayOrderPO.class));
        when(orderMapper.selectOne(any())).thenAnswer(inv -> stored.get());

        TradeOrderService.OrderView view = service.create(command());

        assertThat(view).isNotNull();
        verify(mappingApi, never()).hasActiveMapping(any(), any(), any());
    }

    // ------------------------------------------------------------------
    // P1-8：闸门按"实际选中的号源"判定，无 ACTIVE 台账时不再静默放行
    // ------------------------------------------------------------------

    @Test
    void frozenLedgerOnSelectedSourceRejects() {
        passRiskAndRoute();
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi =
                mock(com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.class);
        // 选中号源 S1 上台账行存在但已被巡检置 FROZEN（findActive 只回 ACTIVE → 空）
        when(mappingApi.findActive("T0001", "M0001", "WXPAY", "S1")).thenReturn(Optional.empty());
        when(mappingApi.findLatestMapping("T0001", "M0001", "WXPAY", "S1")).thenReturn(Optional.of(
                new com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.MappingSnapshot(
                        "T0001", "M0001", "SP1", "WXPAY", "S1", "2000123", null, null,
                        "REPORTED", null, Set.of(), null, "VALID", null, null, null)));
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "channelMerchantMappingApi", mappingApi);

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("报备未完成");
        verify(orderMapper, never()).insert(any(PayOrderPO.class));
    }

    @Test
    void legacySourceWithoutLedgerRejectsInvalidCredentialSubMchid() {
        passRiskAndRoute();
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi =
                mock(com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.class);
        when(mappingApi.findActive("T0001", "M0001", "WXPAY", "S1")).thenReturn(Optional.empty());
        when(mappingApi.findLatestMapping("T0001", "M0001", "WXPAY", "S1"))
                .thenReturn(Optional.empty());
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "channelMerchantMappingApi", mappingApi);
        // 未迁移存量：显式回退凭证 subMchId 校验——subMchId == spMchId 触发红线 10
        com.pay.milipay.contracts.channel.ChannelCredentialApi credentialApi =
                mock(com.pay.milipay.contracts.channel.ChannelCredentialApi.class);
        when(credentialApi.activeCredential("SP1", "S1")).thenReturn(Optional.of(
                new com.pay.milipay.contracts.channel.ChannelCredentialApi.CredentialSnapshot(
                        "SP1", "S1", "WXPAY", "V1", true, "1900000109", "1900000109",
                        null, null, null, null, null, null, null, null, null, null,
                        LocalDateTime.now())));
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "channelCredentialApi", credentialApi);

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("红线 10");
        verify(orderMapper, never()).insert(any(PayOrderPO.class));
    }

    @Test
    void legacySourceWithoutLedgerAcceptsDistinctCredentialSubMchid() {
        passRiskAndRoute();
        com.pay.milipay.contracts.channel.ChannelMerchantMappingApi mappingApi =
                mock(com.pay.milipay.contracts.channel.ChannelMerchantMappingApi.class);
        when(mappingApi.findActive("T0001", "M0001", "WXPAY", "S1")).thenReturn(Optional.empty());
        when(mappingApi.findLatestMapping("T0001", "M0001", "WXPAY", "S1"))
                .thenReturn(Optional.empty());
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "channelMerchantMappingApi", mappingApi);
        // 未迁移存量：凭证 subMchId 非空且 ≠ spMchId → 显式存量回退放行（后续因凭证缺密钥
        // 在适配器就绪检查处拒绝，证明台账闸门已通过、未静默卡在报备校验）
        com.pay.milipay.contracts.channel.ChannelCredentialApi credentialApi =
                mock(com.pay.milipay.contracts.channel.ChannelCredentialApi.class);
        when(credentialApi.activeCredential("SP1", "S1")).thenReturn(Optional.of(
                new com.pay.milipay.contracts.channel.ChannelCredentialApi.CredentialSnapshot(
                        "SP1", "S1", "WXPAY", "V1", true, "1900000109", "2000123",
                        null, null, null, null, null, null, null, null, null, null,
                        LocalDateTime.now())));
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "channelCredentialApi", credentialApi);

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("渠道适配器凭据未配置");
    }

    // ------------------------------------------------------------------
    // P1-14：成本/归属校验前置，预占成功后的失败路径必须释放预占
    // ------------------------------------------------------------------

    @Test
    void missingAttributionSnapshotDoesNotReserveCapacity() {
        passRiskAndRoute();
        when(attributionSnapshotApi.resolve(any())).thenReturn(Optional.empty());
        com.pay.milipay.contracts.channel.CapacityReservationApi capacity =
                mock(com.pay.milipay.contracts.channel.CapacityReservationApi.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "capacityReservationApi", capacity);

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("成本/费率版本缺失");
        verify(capacity, never()).reserve(any(), org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void attributionOwnerMismatchDoesNotReserveCapacity() {
        when(riskApi.evaluate(any())).thenReturn(RiskApi.RiskDecision.pass(List.of()));
        when(routeApi.decide(any())).thenReturn(new RouteApi.RouteDecision(true, "S1", "WXPAY", null,
                List.of(), List.of(), 100, 1, "SP1"));
        when(attributionSnapshotApi.resolve(any())).thenReturn(Optional.of(
                new AttributionSnapshotApi.Snapshot("T0001", "M0001", "APP1", "SP2", "SP1",
                        "WXPAY", "S1", "CV1", "RV1", 30, 0L, 500L, LocalDateTime.now())));
        com.pay.milipay.contracts.channel.CapacityReservationApi capacity =
                mock(com.pay.milipay.contracts.channel.CapacityReservationApi.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "capacityReservationApi", capacity);

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不一致");
        verify(capacity, never()).reserve(any(), org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyLong());
    }

    @Test
    void duplicateOrderPersistsReleaseReservedCapacity() {
        passRiskAndRoute();
        com.pay.milipay.contracts.channel.CapacityReservationApi capacity =
                mock(com.pay.milipay.contracts.channel.CapacityReservationApi.class);
        when(capacity.reserve("S1", 1000L, 1800L)).thenReturn(true);
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "capacityReservationApi", capacity);
        // 并发同键：落单撞唯一键 → 幂等冲突 → 必须释放预占
        org.springframework.dao.DuplicateKeyException duplicate =
                new org.springframework.dao.DuplicateKeyException("uk conflict");
        when(orderMapper.insert(any(PayOrderPO.class))).thenThrow(duplicate);
        when(orderMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.create(command())).isInstanceOf(BizException.class);
        verify(capacity).reserve("S1", 1000L, 1800L);
        verify(capacity).release("S1", 1000L);
    }

    @Test
    void transactionFailureReleasesReservedCapacity() {
        passRiskAndRoute();
        com.pay.milipay.contracts.channel.CapacityReservationApi capacity =
                mock(com.pay.milipay.contracts.channel.CapacityReservationApi.class);
        when(capacity.reserve("S1", 1000L, 1800L)).thenReturn(true);
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                "capacityReservationApi", capacity);
        // 落单成功但收敛事务失败（渠道回写异常）→ 预占必须释放
        java.util.concurrent.atomic.AtomicReference<PayOrderPO> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(inv -> { stored.set(inv.getArgument(0)); return 1; })
                .when(orderMapper).insert(any(PayOrderPO.class));
        when(orderMapper.selectOne(any())).thenAnswer(inv -> stored.get());
        when(orderMapper.update(any(), any()))
                .thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(RuntimeException.class);
        verify(capacity).reserve("S1", 1000L, 1800L);
        verify(capacity).release("S1", 1000L);
    }

    // ------------------------------------------------------------------
    // S06：UNKNOWN 列表筛选（status='PAYING' AND channel_status='UNKNOWN'）
    // ------------------------------------------------------------------

    @Test
    void pageOrders_filters_by_channel_status_combination() {
        PayOrderPO unknown = new PayOrderPO();
        unknown.tenantId = "T0001";
        unknown.mchNo = "M0001";
        unknown.outTradeNo = "OUT1";
        unknown.payNo = "PAY1";
        unknown.status = "PAYING";
        unknown.channelStatus = "UNKNOWN";
        unknown.amount = 1000L;
        when(orderMapper.selectCount(any())).thenReturn(1L);
        when(orderMapper.selectList(any())).thenReturn(List.of(unknown), List.of());

        PageResult<OrderView> result = service.pageOrders("T0001", null, null, null,
                "PAYING", "UNKNOWN", 1, 20);

        assertThat(result.total()).isEqualTo(1L);
        assertThat(result.list().get(0).channelStatus()).isEqualTo("UNKNOWN");
        org.mockito.ArgumentCaptor<com.pay.milipay.trade.repository.Query> captor =
                org.mockito.ArgumentCaptor.forClass(com.pay.milipay.trade.repository.Query.class);
        // 第一次是本页行查询；第二次是 attempt_count 统计查询（S05 归组展示）
        verify(orderMapper, org.mockito.Mockito.times(2)).selectList(captor.capture());
        com.pay.milipay.trade.repository.Query<?> rowsQuery = captor.getAllValues().get(0);
        String sql = rowsQuery.getSqlSegment().toLowerCase();
        assertThat(sql).contains("status").contains("channel_status");
        assertThat(rowsQuery.toWrapper().getParamNameValuePairs().values())
                .contains("PAYING").contains("UNKNOWN");
    }

    /** S05：列表行带 attempt_no，并附同单号总尝试数 attempt_count（§9.9 展示口径）。 */
    @Test
    void pageOrders_enriches_attempt_no_and_attempt_count() {
        PayOrderPO second = new PayOrderPO();
        second.tenantId = "T0001";
        second.mchNo = "M0001";
        second.outTradeNo = "OUT1";
        second.payNo = "PAY2";
        second.status = "PAYING";
        second.attemptNo = 2;
        second.amount = 1000L;
        PayOrderPO attemptRow = new PayOrderPO();
        attemptRow.outTradeNo = "OUT1";
        attemptRow.mchNo = "M0001";
        when(orderMapper.selectCount(any())).thenReturn(1L);
        // 第一次 selectList 是本页行；第二次是 attemptCount 统计查询
        when(orderMapper.selectList(any())).thenReturn(List.of(second), List.of(attemptRow, attemptRow));

        PageResult<OrderView> result = service.page("T0001", null, null, "M0001", null, 1, 20);

        assertThat(result.list().get(0).attemptNo()).isEqualTo(2);
        assertThat(result.list().get(0).attemptCount()).isEqualTo(2);
    }

    // ------------------------------------------------------------------
    // S06 / T-19：超时关单编排——付款码走 15 秒闸门撤销，普通单走关单
    // ------------------------------------------------------------------

    private PayOrderPO expiredOrder(String scene) {
        PayOrderPO po = new PayOrderPO();
        po.tenantId = "T0001";
        po.payNo = "PAY1";
        po.outTradeNo = "OUT1";
        po.mchNo = "M0001";
        po.scene = scene;
        po.amount = 1000L;
        po.channelCode = "WXPAY";
        po.status = "PAYING";
        po.createdAt = LocalDateTime.now().minusMinutes(5);
        po.expireAt = LocalDateTime.now().minusMinutes(1);
        return po;
    }

    private ChannelAdapter closeAdapter(ChannelState queryState, ChannelState closeState,
                                        ChannelState reverseState) {
        ChannelAdapter adapter = mock(ChannelAdapter.class);
        when(adapter.channelCode()).thenReturn("WXPAY");
        when(adapter.ready()).thenReturn(true);
        when(adapter.queryWithResult(any())).thenReturn(new ChannelAdapter.QueryResult(
                queryState, 1000L, null, null, queryState.name()));
        when(adapter.close(any())).thenReturn(closeState);
        when(adapter.reverse(any())).thenReturn(reverseState);
        return adapter;
    }

    private TradeOrderService serviceWith(ChannelAdapter closeAdapter) {
        return new TradeOrderServiceImpl(orderMapper, traceMapper, attributionMapper,
                routeLogMapper, idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi,
                routeApi, attributionSnapshotApi, List.of(closeAdapter), template, objectMapper,
                notifyProvider, governProvider, limitProvider, abnormalPoolService);
    }

    /** S06/T-19：付款码单查单不明确 → 走撤销（复用 close 的 reverseMicropay 分支），不走关单。 */
    @Test
    void closeExpired_micropay_unknown_goes_reverse_not_close() {
        PayOrderPO po = expiredOrder("MICROPAY");
        when(orderMapper.selectList(any())).thenReturn(List.of(po));
        when(orderMapper.selectOne(any())).thenReturn(po, po, po);
        ChannelAdapter micropay = closeAdapter(ChannelState.UNKNOWN, ChannelState.SUCCESS,
                ChannelState.SUCCESS);
        when(abnormalPoolService.closeRetryExhausted(any(), any())).thenReturn(false);
        TradeOrderService s = serviceWith(micropay);

        int closed = s.closeExpired(LocalDateTime.now());

        assertThat(closed).isEqualTo(1);
        assertThat(po.status).isEqualTo("CLOSED");
        // 撤销 ≠ 关单：付款码不明确单只允许撤销路径（T-19 编排复用 close 的 reverseMicropay 分支）
        verify(micropay, never()).close(any());
        verify(micropay).reverse(any());
    }

    /** S06/T-19：付款码单未满 15 秒撤销窗口 → 跳过、不计入关单失败。 */
    @Test
    void closeExpired_micropay_inside_reverse_window_is_skipped_without_counting() {
        PayOrderPO po = expiredOrder("MICROPAY");
        po.createdAt = LocalDateTime.now().minusSeconds(3);
        when(orderMapper.selectList(any())).thenReturn(List.of(po));
        when(orderMapper.selectOne(any())).thenReturn(po);
        ChannelAdapter micropay = closeAdapter(ChannelState.UNKNOWN, ChannelState.SUCCESS,
                ChannelState.SUCCESS);
        when(abnormalPoolService.closeRetryExhausted(any(), any())).thenReturn(false);
        TradeOrderService s = serviceWith(micropay);

        assertThat(s.closeExpired(LocalDateTime.now())).isZero();
        verify(micropay, never()).reverse(any());
        verify(abnormalPoolService, never()).bumpCloseFailure(any(), any(), any());
    }

    /** S06/§9.5：关单失败 ≥3 次 → 入 PAY_CLOSE_FAIL 异常池并停止自动重试。 */
    @Test
    void closeExpired_three_failures_enter_pool_and_stop_retrying() {
        PayOrderPO po = expiredOrder("NATIVE");
        when(orderMapper.selectList(any())).thenReturn(List.of(po));
        when(orderMapper.selectOne(any())).thenReturn(po);
        ChannelAdapter closing = closeAdapter(ChannelState.PROCESSING, ChannelState.PROCESSING,
                ChannelState.UNKNOWN);
        when(abnormalPoolService.closeRetryExhausted("T0001", "PAY1")).thenReturn(false, false, false, true);
        when(abnormalPoolService.bumpCloseFailure(org.mockito.ArgumentMatchers.eq("T0001"),
                org.mockito.ArgumentMatchers.eq("PAY1"), org.mockito.ArgumentMatchers.anyString()))
                .thenReturn(1, 2, 3);
        TradeOrderService s = serviceWith(closing);

        assertThat(s.closeExpired(LocalDateTime.now())).isZero();
        assertThat(s.closeExpired(LocalDateTime.now())).isZero();
        assertThat(s.closeExpired(LocalDateTime.now())).isZero();
        // 第 4 轮：计数已耗尽，不再调渠道
        assertThat(s.closeExpired(LocalDateTime.now())).isZero();

        verify(abnormalPoolService, org.mockito.Mockito.times(3))
                .bumpCloseFailure(org.mockito.ArgumentMatchers.eq("T0001"),
                        org.mockito.ArgumentMatchers.eq("PAY1"), any());
        // 渠道关单尝试恰为 3 次（第 4 轮直接跳过）
        verify(closing, org.mockito.Mockito.times(3)).queryWithResult(any());
    }

    /** S06：PAY_CLOSE_FAIL 已耗尽的单不再自动关单。 */
    @Test
    void closeExpired_skips_exhausted_orders() {
        PayOrderPO po = expiredOrder("NATIVE");
        when(orderMapper.selectList(any())).thenReturn(List.of(po));
        when(abnormalPoolService.closeRetryExhausted("T0001", "PAY1")).thenReturn(true);
        ChannelAdapter closing = closeAdapter(ChannelState.PROCESSING, ChannelState.PROCESSING,
                ChannelState.UNKNOWN);
        TradeOrderService s = serviceWith(closing);

        assertThat(s.closeExpired(LocalDateTime.now())).isZero();
        verify(orderMapper, never()).selectOne(any());
        verify(closing, never()).queryWithResult(any());
        verify(abnormalPoolService, never()).bumpCloseFailure(any(), any(), any());
    }

    // ------------------------------------------------------------------
    // 契约：countInFlightBySource（S01 号源停用前置）
    // ------------------------------------------------------------------

    @Test
    void countInFlightBySource_filters_by_source_and_in_flight_states() {
        when(orderMapper.selectCount(any())).thenReturn(2L);

        long count = ((TradeOrderServiceImpl) service).countInFlightBySource("SP1", "S1");

        assertThat(count).isEqualTo(2L);
        org.mockito.ArgumentCaptor<com.pay.milipay.trade.repository.Query> captor =
                org.mockito.ArgumentCaptor.forClass(com.pay.milipay.trade.repository.Query.class);
        verify(orderMapper).selectCount(captor.capture());
        String sql = captor.getValue().getSqlSegment().toLowerCase();
        assertThat(sql).contains("source_id").contains("status");
        assertThat(captor.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("S1").contains("PAYING").contains("UNKNOWN");
        assertThat(((TradeOrderServiceImpl) service).countInFlightBySource("SP1", " ")).isZero();
    }
}
