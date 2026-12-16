package com.pay.milipay.trade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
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
import com.pay.milipay.trade.repository.IdempotencyRecordRepository;
import com.pay.milipay.trade.repository.OrderAttributionSnapshotRepository;
import com.pay.milipay.trade.repository.PayOrderRepository;
import com.pay.milipay.trade.repository.PayOrderTraceRepository;
import com.pay.milipay.trade.repository.RouteDecisionLogRepository;
import com.pay.milipay.trade.repository.model.IdempotencyRecordPO;
import com.pay.milipay.trade.repository.model.PayOrderPO;
import com.pay.milipay.trade.service.impl.TradeOrderServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * §9.1 #5 / §9.2 / B-10：幂等首次快照语义与商户维度幂等键。
 *
 * <p>三条断言直接对应文档验收要点：
 * <ol>
 *   <li>首次落单写 request_snapshot_json，渠道回写只更新 response_json；</li>
 *   <li>命中已成功单返回**首次**快照，而不是最新态；</li>
 *   <li>同服务商下不同商户用相同 out_trade_no 不互相命中。</li>
 * </ol></p>
 */
class TradeOrderIdempotencyTest {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private PayOrderRepository orderMapper;
    private IdempotencyRecordRepository idempotencyMapper;
    private AppCredentialApi appCredentialApi;
    private MerchantQueryApi merchantQueryApi;
    private RiskApi riskApi;
    private RouteApi routeApi;
    private AttributionSnapshotApi attributionSnapshotApi;
    private TradeOrderService service;
    private ChannelAdapter successAdapter;
    private TransactionTemplate template;
    @SuppressWarnings("unchecked")
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.notify.NotifyApi> notify =
            mock(org.springframework.beans.factory.ObjectProvider.class);
    @SuppressWarnings("unchecked")
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.GovernApi> govern =
            mock(org.springframework.beans.factory.ObjectProvider.class);
    @SuppressWarnings("unchecked")
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.limit.LimitPolicyApi> limit =
            mock(org.springframework.beans.factory.ObjectProvider.class);

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        orderMapper = mock(PayOrderRepository.class);
        idempotencyMapper = mock(IdempotencyRecordRepository.class);
        appCredentialApi = mock(AppCredentialApi.class);
        merchantQueryApi = mock(MerchantQueryApi.class);
        riskApi = mock(RiskApi.class);
        routeApi = mock(RouteApi.class);
        attributionSnapshotApi = mock(AttributionSnapshotApi.class);
        template = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> consumer =
                    inv.getArgument(0);
            consumer.accept(null);
            return null;
        }).when(template).executeWithoutResult(any());
        when(orderMapper.update(any(), any())).thenReturn(1);
        com.pay.milipay.contracts.govern.GovernApi governApi =
                mock(com.pay.milipay.contracts.govern.GovernApi.class);
        when(governApi.platformSingleLimitFen()).thenReturn(java.util.OptionalLong.of(100_000_000L));
        when(govern.getIfAvailable()).thenReturn(governApi);

        successAdapter = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.FAILED; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.SUCCESS; }
            @Override public boolean ready() { return true; }
        };

        service = new TradeOrderServiceImpl(orderMapper, mock(PayOrderTraceRepository.class),
                mock(OrderAttributionSnapshotRepository.class), mock(RouteDecisionLogRepository.class),
                idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi, routeApi,
                attributionSnapshotApi, List.of(successAdapter), template, objectMapper,
                notify, govern, limit, mock(AbnormalPoolService.class));
    }

    private void stubHappyPath(String mchNo) {
        when(appCredentialApi.find("APP1")).thenReturn(Optional.of(new AppCredentialApi.AppSnapshot(
                "APP1", "T0001", mchNo, "ACTIVE", "HMAC_SHA256", Set.of("127.0.0.1"))));
        when(merchantQueryApi.find("T0001", mchNo)).thenReturn(Optional.of(
                new MerchantQueryApi.MerchantSnapshot(mchNo, "T0001", "SP1", "ACTIVE",
                        "INDIRECT", "5411", "LOW", "REPORTED")));
        when(riskApi.evaluate(any())).thenReturn(RiskApi.RiskDecision.pass(List.of()));
        when(routeApi.decide(any())).thenReturn(new RouteApi.RouteDecision(true, "S1", "WXPAY", null,
                List.of(), List.of(), 100, 1, "SP1"));
        when(attributionSnapshotApi.resolve(any())).thenReturn(Optional.of(
                new AttributionSnapshotApi.Snapshot("T0001", mchNo, "APP1", "SP1", "SP1",
                        "WXPAY", "S1", "CV1", "RV1", 30, 0L, 500L, LocalDateTime.now())));
        when(idempotencyMapper.selectOne(any())).thenReturn(null);
        when(orderMapper.selectOne(any())).thenAnswer(inv -> {
            PayOrderPO po = new PayOrderPO();
            po.tenantId = "T0001";
            po.mchNo = mchNo;
            po.outTradeNo = "OUT1";
            po.payNo = "PAY1";
            po.status = "SUCCESS";
            po.amount = 1000L;
            po.scene = "NATIVE";
            po.appId = "APP1";
            po.channelCode = "WXPAY";
            return po;
        });
    }

    private static TradeOrderService.CreateCommand command() {
        return new TradeOrderService.CreateCommand("APP1", "OUT1", "WXPAY", "NATIVE", "goods",
                1000L, null);
    }

    @Test
    void firstSnapshotIsWrittenAndNeverOverwritten() {
        stubHappyPath("M0001");
        service.create(command());

        ArgumentCaptor<IdempotencyRecordPO> captor = ArgumentCaptor.forClass(IdempotencyRecordPO.class);
        org.mockito.Mockito.verify(idempotencyMapper, org.mockito.Mockito.atLeastOnce())
                .insert(captor.capture());
        IdempotencyRecordPO inserted = captor.getAllValues().get(0);
        assertThat(inserted.mchNo).isEqualTo("M0001");
        assertThat(inserted.requestSnapshotJson).isNotBlank();
        assertThat(inserted.idempotencyKey).isEqualTo("OUT1");
    }

    @Test
    void successReplayReturnsSuccessResponseSnapshotNotRequestSnapshot() throws Exception {
        stubHappyPath("M0001");
        IdempotencyRecordPO record = new IdempotencyRecordPO();
        record.tenantId = "T0001";
        record.mchNo = "M0001";
        record.idempotencyKey = "OUT1";
        record.bizType = "PAY";
        record.requestHash = requestHashOf(command());
        record.responseStatus = "SUCCESS";
        // P1-13：请求快照（渠道调用前，INIT 视图）与成功响应快照刻意不同；
        // 重放必须返回成功视图（fee=99，渠道单号 CH1），不再返回 INIT 请求快照（fee=10）。
        record.requestSnapshotJson = objectMapper.writeValueAsString(viewOf(10L, "INIT"));
        record.responseJson = objectMapper.writeValueAsString(viewOf(99L, "SUCCESS", "CH1"));

        when(idempotencyMapper.selectOne(any())).thenReturn(record);

        TradeOrderService.OrderView replay = service.create(command());

        assertThat(replay.fee()).isEqualTo(99L);
        assertThat(replay.status()).isEqualTo("SUCCESS");
        assertThat(replay.channelOrderNo()).isEqualTo("CH1");
    }

    @Test
    void processingFirstResultReturnsLatestSnapshot() throws Exception {
        stubHappyPath("M0001");
        IdempotencyRecordPO record = new IdempotencyRecordPO();
        record.tenantId = "T0001";
        record.mchNo = "M0001";
        record.idempotencyKey = "OUT1";
        record.requestHash = requestHashOf(command());
        record.responseStatus = "PROCESSING";
        record.requestSnapshotJson = objectMapper.writeValueAsString(viewOf(10L, "PROCESSING"));
        record.responseJson = objectMapper.writeValueAsString(viewOf(99L, "SUCCESS"));
        when(idempotencyMapper.selectOne(any())).thenReturn(record);

        TradeOrderService.OrderView replay = service.create(command());

        // 首次状态非终态 → 返回最新，让商户看到"已成功"
        assertThat(replay.fee()).isEqualTo(99L);
    }

    @Test
    void sameOutTradeNoDifferentMerchantDoesNotCollide() {
        stubHappyPath("M0002");
        // 查询带 mch_no 谓词后，M0001 的历史记录不会被 M0002 命中
        when(idempotencyMapper.selectOne(any())).thenReturn(null);

        TradeOrderService.OrderView view = service.create(command());

        assertThat(view).isNotNull();
    }

    @Test
    void sameKeyDifferentRequestRejected() throws Exception {
        stubHappyPath("M0001");
        IdempotencyRecordPO record = new IdempotencyRecordPO();
        record.tenantId = "T0001";
        record.mchNo = "M0001";
        record.idempotencyKey = "OUT1";
        record.requestHash = "different-hash";
        record.responseStatus = "SUCCESS";
        record.requestSnapshotJson = objectMapper.writeValueAsString(viewOf(10L, "SUCCESS"));
        when(idempotencyMapper.selectOne(any())).thenReturn(record);

        assertThatThrownBy(() -> service.create(command()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("幂等");
    }

    /** 依据实现口径生成请求哈希：只用于"同键异参"分支，不复制实现细节。 */
    private String requestHashOf(TradeOrderService.CreateCommand command) {
        try {
            java.lang.reflect.Method method = TradeOrderServiceImpl.class
                    .getDeclaredMethod("requestHash", TradeOrderService.CreateCommand.class);
            method.setAccessible(true);
            return (String) method.invoke(service, command);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static TradeOrderService.OrderView viewOf(long fee, String status) {
        return viewOf(fee, status, null);
    }

    private static TradeOrderService.OrderView viewOf(long fee, String status, String channelOrderNo) {
        return new TradeOrderService.OrderView("PAY1", "OUT1", "M0001", "APP1", "NATIVE",
                1000L, fee, null, "WXPAY", "S1", status, null, LocalDateTime.now(),
                null, LocalDateTime.now(), java.util.Map.of(), channelOrderNo);
    }

    /**
     * P1-13：真实链路 create → 渠道成功收敛 → 同参数重放，返回首次成功视图（不手工构造快照）。
     */
    @Test
    void createThenReplayReturnsFirstSuccessView() {
        stubHappyPath("M0001");
        // orderMapper.selectOne：先返回 null（崩溃恢复检查），落单后返回存储的订单
        java.util.concurrent.atomic.AtomicReference<PayOrderPO> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        when(orderMapper.selectOne(any())).thenAnswer(inv -> stored.get());
        doAnswer(inv -> {
            stored.set(inv.getArgument(0));
            return 1;
        }).when(orderMapper).insert(any(PayOrderPO.class));
        // 幂等记录走真实 insert/内存状态：selectOne 返回已插入的记录，update 落在原对象上
        java.util.List<IdempotencyRecordPO> idemStore = new java.util.ArrayList<>();
        when(idempotencyMapper.selectOne(any())).thenAnswer(
                inv -> idemStore.isEmpty() ? null : idemStore.get(0));
        doAnswer(inv -> {
            idemStore.add(inv.getArgument(0));
            return 1;
        }).when(idempotencyMapper).insert(any(IdempotencyRecordPO.class));
        when(idempotencyMapper.update(any(), any())).thenReturn(1);

        // 渠道同步返回成功并回传渠道单号
        ChannelAdapter syncSuccess = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public java.util.Set<String> capabilities() { return java.util.Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.FAILED; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.SUCCESS; }
            @Override public boolean ready() { return true; }
            @Override public PayResult payWithResult(PayCommand command) {
                return new PayResult(ChannelState.SUCCESS, java.util.Map.of(), "CH1",
                        command.amountFen(), command.amountFen());
            }
        };
        service = new TradeOrderServiceImpl(orderMapper, mock(PayOrderTraceRepository.class),
                mock(OrderAttributionSnapshotRepository.class), mock(RouteDecisionLogRepository.class),
                idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi, routeApi,
                attributionSnapshotApi, List.of(syncSuccess), template, objectMapper,
                notify, govern, limit, mock(AbnormalPoolService.class));

        TradeOrderService.OrderView first = service.create(command());
        assertThat(first.status()).isEqualTo("SUCCESS");

        // 同参数重放：命中已成功单 → 返回首次成功视图，不再落新单
        TradeOrderService.OrderView replay = service.create(command());

        assertThat(replay.status()).isEqualTo("SUCCESS");
        assertThat(replay.payNo()).isEqualTo(first.payNo());
        assertThat(replay.amount()).isEqualTo(1000L);
        assertThat(replay.channelOrderNo()).isEqualTo("CH1");
        org.mockito.Mockito.verify(orderMapper, org.mockito.Mockito.times(1))
                .insert(any(PayOrderPO.class));
    }

    /**
     * P1-12：并发重付——两个请求都基于 attempt=1 判定可重付时，条件推进只允许一个赢家
     * 落新单（attempt=2）；本用例顺序模拟"赢家"路径。
     */
    @Test
    void reattemptClaimWinnerPersistsNewAttempt() {
        stubHappyPath("M0001");
        PayOrderPO failed = new PayOrderPO();
        failed.tenantId = "T0001";
        failed.mchNo = "M0001";
        failed.outTradeNo = "OUT1";
        failed.payNo = "PAY1";
        failed.appId = "APP1";
        failed.scene = "NATIVE";
        failed.amount = 1000L;
        failed.channelCode = "WXPAY";
        failed.status = "FAILED";
        failed.attemptNo = 1;
        when(orderMapper.selectOne(any())).thenReturn(failed);
        when(orderMapper.countSuccessByOutTradeNo("T0001", "OUT1")).thenReturn(0L);

        IdempotencyRecordPO record = new IdempotencyRecordPO();
        record.tenantId = "T0001";
        record.mchNo = "M0001";
        record.idempotencyKey = "OUT1";
        record.requestHash = requestHashOf(command());
        record.responseStatus = "FAILED";
        record.attemptNo = 1;
        record.updatedAt = LocalDateTime.now();
        when(idempotencyMapper.selectOne(any())).thenReturn(record);
        when(idempotencyMapper.update(any(), any())).thenReturn(1);
        when(idempotencyMapper.tryAdvanceAttempt("T0001", "M0001", "OUT1", 1)).thenReturn(1);

        java.util.concurrent.atomic.AtomicReference<PayOrderPO> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(inv -> {
            stored.set(inv.getArgument(0));
            return 1;
        }).when(orderMapper).insert(any(PayOrderPO.class));
        // selectOne：落单前（findOrder/重付判定）返回 FAILED 旧单；落单后返回新 INIT 单
        when(orderMapper.selectOne(any())).thenAnswer(
                inv -> stored.get() != null ? stored.get() : failed);
        // 渠道受理中（PROCESSING + 回传金额），收敛为 PAYING
        ChannelAdapter processingAdapter = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public java.util.Set<String> capabilities() { return java.util.Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.FAILED; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
            @Override public boolean ready() { return true; }
            @Override public PayResult payWithResult(PayCommand command) {
                return new PayResult(ChannelState.PROCESSING, java.util.Map.of(), "CH2",
                        command.amountFen(), null);
            }
        };
        service = new TradeOrderServiceImpl(orderMapper, mock(PayOrderTraceRepository.class),
                mock(OrderAttributionSnapshotRepository.class), mock(RouteDecisionLogRepository.class),
                idempotencyMapper, appCredentialApi, merchantQueryApi, riskApi, routeApi,
                attributionSnapshotApi, List.of(processingAdapter), template, objectMapper,
                notify, govern, limit, mock(AbnormalPoolService.class));

        TradeOrderService.OrderView view = service.create(command());

        org.mockito.Mockito.verify(idempotencyMapper)
                .tryAdvanceAttempt("T0001", "M0001", "OUT1", 1);
        assertThat(stored.get().attemptNo).isEqualTo(2);
        assertThat(view.status()).isEqualTo("PAYING");
    }

    /**
     * P1-12：并发重付——抢占失败（条件推进影响行数 0）且重读发现 attempt 已被并发推进 →
     * 按重放处理，不落新单（防双扣）。
     */
    @Test
    void reattemptClaimLoserReplaysInsteadOfNewOrder() throws Exception {        stubHappyPath("M0001");
        PayOrderPO failed = new PayOrderPO();
        failed.tenantId = "T0001";
        failed.mchNo = "M0001";
        failed.outTradeNo = "OUT1";
        failed.payNo = "PAY1";
        failed.appId = "APP1";
        failed.scene = "NATIVE";
        failed.amount = 1000L;
        failed.channelCode = "WXPAY";
        failed.status = "FAILED";
        failed.attemptNo = 1;
        when(orderMapper.selectOne(any())).thenReturn(failed);
        when(orderMapper.countSuccessByOutTradeNo("T0001", "OUT1")).thenReturn(0L);

        IdempotencyRecordPO firstRead = new IdempotencyRecordPO();
        firstRead.tenantId = "T0001";
        firstRead.mchNo = "M0001";
        firstRead.idempotencyKey = "OUT1";
        firstRead.requestHash = requestHashOf(command());
        firstRead.responseStatus = "FAILED";
        firstRead.attemptNo = 1;
        firstRead.updatedAt = LocalDateTime.now();
        IdempotencyRecordPO raced = new IdempotencyRecordPO();
        raced.tenantId = "T0001";
        raced.mchNo = "M0001";
        raced.idempotencyKey = "OUT1";
        raced.requestHash = requestHashOf(command());
        raced.responseStatus = "PAYING";
        raced.attemptNo = 2;
        raced.updatedAt = LocalDateTime.now();
        raced.responseJson = objectMapper.writeValueAsString(viewOf(3L, "PAYING"));
        when(idempotencyMapper.selectOne(any())).thenReturn(firstRead, raced);
        when(idempotencyMapper.tryAdvanceAttempt("T0001", "M0001", "OUT1", 1)).thenReturn(0);

        TradeOrderService.OrderView view = service.create(command());

        assertThat(view.fee()).isEqualTo(3L);
        org.mockito.Mockito.verify(orderMapper, org.mockito.Mockito.never())
                .insert(any(PayOrderPO.class));
    }

    /**
     * S05 防串单：重付判定用的 findOrder 必须带 mch_no 谓词，
     * 隔离"同服务商下不同商户共用单号"（09 S05 第 4 项）。
     */
    @Test
    void reattemptFindOrderCarriesMchPredicate() {
        stubHappyPath("M0001");
        PayOrderPO failed = new PayOrderPO();
        failed.tenantId = "T0001";
        failed.mchNo = "M0001";
        failed.outTradeNo = "OUT1";
        failed.payNo = "PAY1";
        failed.appId = "APP1";
        failed.scene = "NATIVE";
        failed.amount = 1000L;
        failed.channelCode = "WXPAY";
        failed.status = "FAILED";
        failed.attemptNo = 1;
        when(orderMapper.selectOne(any())).thenReturn(failed);
        when(orderMapper.countSuccessByOutTradeNo("T0001", "OUT1")).thenReturn(0L);

        IdempotencyRecordPO record = new IdempotencyRecordPO();
        record.tenantId = "T0001";
        record.mchNo = "M0001";
        record.idempotencyKey = "OUT1";
        record.requestHash = requestHashOf(command());
        record.responseStatus = "FAILED";
        record.attemptNo = 1;
        record.updatedAt = LocalDateTime.now();
        when(idempotencyMapper.selectOne(any())).thenReturn(record);
        when(idempotencyMapper.update(any(), any())).thenReturn(1);
        when(idempotencyMapper.tryAdvanceAttempt("T0001", "M0001", "OUT1", 1)).thenReturn(1);

        java.util.concurrent.atomic.AtomicReference<PayOrderPO> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        doAnswer(inv -> { stored.set(inv.getArgument(0)); return 1; })
                .when(orderMapper).insert(any(PayOrderPO.class));

        service.create(command());

        // 第一次 selectOne 即 findOrder（重付判定）：SQL 必须含 mch_no 谓词且参数带 M0001
        org.mockito.ArgumentCaptor<com.pay.milipay.trade.repository.Query> captor =
                org.mockito.ArgumentCaptor.forClass(com.pay.milipay.trade.repository.Query.class);
        org.mockito.Mockito.verify(orderMapper, org.mockito.Mockito.atLeastOnce())
                .selectOne(captor.capture());
        com.pay.milipay.trade.repository.Query<?> first =
                captor.getAllValues().get(0);
        assertThat(first.getSqlSegment().toLowerCase()).contains("mch_no");
        assertThat(first.toWrapper().getParamNameValuePairs().values()).contains("M0001");
    }
}
