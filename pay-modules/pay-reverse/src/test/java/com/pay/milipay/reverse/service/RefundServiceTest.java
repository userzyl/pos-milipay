package com.pay.milipay.reverse.service;

import com.pay.milipay.reverse.*;
import com.pay.milipay.reverse.service.*;
import com.pay.milipay.reverse.repository.*;
import com.pay.milipay.reverse.repository.model.*;

import com.pay.milipay.reverse.service.impl.RefundServiceImpl;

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
import com.pay.milipay.reverse.repository.model.IdempotencyRecordPO;
import com.pay.milipay.reverse.repository.model.RefundOrderPO;
import com.pay.milipay.reverse.repository.RefundIdempotencyRepository;
import com.pay.milipay.reverse.repository.RefundOrderRepository;
import com.pay.milipay.reverse.repository.RefundOrderTraceRepository;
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

    @Mock private RefundOrderRepository refundMapper;
    @Mock private RefundOrderTraceRepository traceMapper;
    @Mock private RefundIdempotencyRepository idempotencyMapper;
    @Mock private TradeQueryApi tradeQueryApi;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private TransactionTemplate template;
    private ChannelAdapter adapter;
    private final java.util.concurrent.atomic.AtomicInteger globalRefundCalls =
            new java.util.concurrent.atomic.AtomicInteger();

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
            @Override public ChannelState refund(RefundCommand command) {
                globalRefundCalls.incrementAndGet();
                return ChannelState.SUCCESS;
            }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
        };
        globalRefundCalls.set(0);
        when(idempotencyMapper.selectOne(any())).thenReturn(null);
        when(refundMapper.selectList(any())).thenReturn(List.of());
        // F13：新租户谓词方法与既有 mock 语义对齐，避免测试全部重写
        when(refundMapper.selectByRefundNo(any(), any()))
                .thenAnswer(inv -> refundMapper.selectOne(any()));
        when(refundMapper.selectForUpdateByPayNo(any(), any()))
                .thenAnswer(inv -> refundMapper.selectList(any()));
        when(refundMapper.sumOccupiedByPayNo(any(), any()))
                .thenAnswer(inv -> refundMapper.selectList(any()).stream()
                        .mapToLong(r -> r.amount == null ? 0L : r.amount).sum());
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.notify.NotifyApi> notifyProvider() {
        return mock(org.springframework.beans.factory.ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.risk.RiskApi> riskProvider() {
        com.pay.milipay.contracts.risk.RiskApi risk =
                mock(com.pay.milipay.contracts.risk.RiskApi.class);
        when(risk.underLegalHold(any(com.pay.milipay.contracts.risk.RiskApi.HoldScope.class)))
                .thenReturn(false);
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.risk.RiskApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(risk);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi> freezeProvider() {
        com.pay.milipay.contracts.settle.AccountFreezeApi freeze =
                mock(com.pay.milipay.contracts.settle.AccountFreezeApi.class);
        when(freeze.freeze(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any()))
                .thenReturn("FR1");
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi>
                provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(freeze);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.GovernApi>
            governProvider(long autoApproveLimitFen) {
        com.pay.milipay.contracts.govern.GovernApi govern =
                mock(com.pay.milipay.contracts.govern.GovernApi.class);
        when(govern.refundAutoApproveLimitFen())
                .thenReturn(java.util.OptionalLong.of(autoApproveLimitFen));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.GovernApi>
                provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(govern);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.merchant.MerchantQueryApi>
            merchantProvider() {
        com.pay.milipay.contracts.merchant.MerchantQueryApi merchant =
                mock(com.pay.milipay.contracts.merchant.MerchantQueryApi.class);
        when(merchant.limits(any(), any())).thenReturn(Optional.empty());
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.merchant.MerchantQueryApi>
                provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(merchant);
        return provider;
    }

    private RefundService service() {
        return new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper, tradeQueryApi,
                List.of(adapter), template, objectMapper,
                notifyProvider(), riskProvider(), freezeProvider(),
                governProvider(Long.MAX_VALUE), merchantProvider());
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
        verify(traceMapper, org.mockito.Mockito.atLeast(2)).insert(any(com.pay.milipay.reverse.repository.model.RefundOrderTracePO.class));
    }

    private final AtomicReference<RefundOrderPO> stored = new AtomicReference<>();

    @Test
    void refund_uses_source_adapter_instead_of_global_adapter() {
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("PAY1", "T0001", "M0001", "WXPAY", 1000, 1000,
                        "SUCCESS", "S_B")));
        doAnswer(inv -> {
            stored.set(inv.getArgument(0));
            return 1;
        }).when(refundMapper).insert(any(RefundOrderPO.class));
        when(refundMapper.selectOne(any())).thenAnswer(inv -> stored.get());

        ChannelAdapter sourceAdapter = mock(ChannelAdapter.class);
        when(sourceAdapter.channelCode()).thenReturn("WXPAY");
        when(sourceAdapter.ready()).thenReturn(true);
        when(sourceAdapter.refund(any())).thenReturn(ChannelState.SUCCESS);
        com.pay.milipay.contracts.channel.ChannelAdapterProviderApi provider =
                mock(com.pay.milipay.contracts.channel.ChannelAdapterProviderApi.class);
        when(provider.resolveBySource("WXPAY", "S_B")).thenReturn(sourceAdapter);

        RefundService svc = service();
        org.springframework.test.util.ReflectionTestUtils.setField(
                svc, "channelAdapterProvider", provider);
        svc.apply(command(300));

        // 必须由号源 S_B 的实例发请求，全局适配器不得被使用（多服务商不串号）。
        verify(sourceAdapter).refund(any());
        assertThat(globalRefundCalls.get()).isZero();
    }

    @Test
    void refund_adapter_not_ready_is_config_error_not_system_error() {
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("PAY1", "T0001", "M0001", "WXPAY", 1000, 1000,
                        "SUCCESS", "S_B")));
        doAnswer(inv -> {
            stored.set(inv.getArgument(0));
            return 1;
        }).when(refundMapper).insert(any(RefundOrderPO.class));
        when(refundMapper.selectOne(any())).thenAnswer(inv -> stored.get());

        com.pay.milipay.contracts.channel.ChannelAdapterProviderApi provider =
                mock(com.pay.milipay.contracts.channel.ChannelAdapterProviderApi.class);
        when(provider.resolveBySource("WXPAY", "S_B"))
                .thenThrow(new com.pay.milipay.adapters.spi.AdapterNotReadyException("号源无生效凭证"));

        RefundService svc = service();
        org.springframework.test.util.ReflectionTestUtils.setField(
                svc, "channelAdapterProvider", provider);

        assertThatThrownBy(() -> svc.apply(command(300)))
                .isInstanceOf(BizException.class)
                .satisfies(e -> assertThat(((BizException) e).errorCode().code())
                        .isEqualTo(com.pay.milipay.common.error.CommonErrorCode.ADAPTER_NOT_READY.code()));
        assertThat(globalRefundCalls.get()).isZero();
    }

    @Test
    void refund_base_uses_paid_amount_not_order_amount() {
        // V-15：下单 1200、实付 1000（优惠 200），可退基数必须是 1000。
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("PAY1", "T0001", "M0001", "WXPAY", 1200, 1000, "SUCCESS")));
        assertThatThrownBy(() -> service().apply(command(1001)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("可退 1000 分");

        doAnswer(inv -> {
            stored.set(inv.getArgument(0));
            return 1;
        }).when(refundMapper).insert(any(RefundOrderPO.class));
        when(refundMapper.selectOne(any())).thenAnswer(inv -> stored.get());

        RefundService.RefundView view = service().apply(command(1000));
        assertThat(view.refundableBefore()).isEqualTo(1000);
        assertThat(view.refundableAfter()).isZero();
    }

    @Test
    void refund_base_missing_paid_amount_fails_closed() {
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("PAY1", "T0001", "M0001", "WXPAY", 1000, 0, "SUCCESS")));
        assertThatThrownBy(() -> service().apply(command(100)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("实付金额缺失");
        verify(refundMapper, never()).insert(any(RefundOrderPO.class));
    }

    @Test
    void applyPending_same_key_returns_existing_and_different_amount_conflicts() {
        RefundOrderPO existing = new RefundOrderPO();
        existing.refundNo = "RF0"; existing.outRefundNo = "RF_OUT1"; existing.payNo = "PAY1";
        existing.tenantId = "T0001"; existing.amount = 100L;
        when(refundMapper.selectOne(any())).thenReturn(existing);

        RefundService service = service();
        assertThat(service.applyPending(command(100)).refundNo()).isEqualTo("RF0");
        assertThatThrownBy(() -> service.applyPending(command(200)))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("10200008"));
        verify(refundMapper, never()).insert(any(RefundOrderPO.class));
    }

    @Test
    void applyPending_different_keys_cannot_exceed_occupied_base() {
        when(refundMapper.selectOne(any())).thenReturn(null);
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        RefundOrderPO occupied = new RefundOrderPO();
        occupied.payNo = "PAY1"; occupied.amount = 600L; occupied.status = "APPLIED";
        when(refundMapper.selectList(any())).thenReturn(List.of(occupied));

        assertThatThrownBy(() -> service().applyPending(
                new RefundService.ApplyCommand("T0001", "PAY1", "RF_OUT2", 600, "USER", "APP1", "WXPAY")))
                .isInstanceOfSatisfying(BizException.class,
                        e -> assertThat(e.errorCode().code()).isEqualTo("20100002"));
        verify(refundMapper, never()).insert(any(RefundOrderPO.class));
    }

    @SuppressWarnings("unchecked")
    @Test
    void applyPending_fails_closed_when_risk_missing() {
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.risk.RiskApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(null);
        RefundService service = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper,
                tradeQueryApi, List.of(adapter), template, objectMapper, notifyProvider(),
                provider, freezeProvider(), governProvider(Long.MAX_VALUE), merchantProvider());
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        assertThatThrownBy(() -> service.applyPending(command(100)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("风控");
    }

    @SuppressWarnings("unchecked")
    @Test
    void applyPending_rejects_legal_hold() {
        com.pay.milipay.contracts.risk.RiskApi risk =
                mock(com.pay.milipay.contracts.risk.RiskApi.class);
        when(risk.underLegalHold(any(com.pay.milipay.contracts.risk.RiskApi.HoldScope.class)))
                .thenReturn(true);
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.risk.RiskApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(risk);
        RefundService service = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper,
                tradeQueryApi, List.of(adapter), template, objectMapper, notifyProvider(),
                provider, freezeProvider(), governProvider(Long.MAX_VALUE), merchantProvider());
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        assertThatThrownBy(() -> service.applyPending(command(100)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("保全");
    }

    @SuppressWarnings("unchecked")
    @org.junit.jupiter.api.Test
    void execute_freezes_and_submits_channel_then_settles() {
        RefundOrderPO po = new RefundOrderPO();
        po.refundNo = "RF1";
        po.outRefundNo = "OUT1";
        po.payNo = "PAY1";
        po.tenantId = "T0001";
        po.amount = 300L;
        po.status = "APPROVING";
        po.approvedBy = "U1";
        po.appliedBy = "U0";
        when(refundMapper.selectOne(any())).thenReturn(po);
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        com.pay.milipay.contracts.settle.AccountFreezeApi freeze =
                mock(com.pay.milipay.contracts.settle.AccountFreezeApi.class);
        when(freeze.freeze("T0001", "M0001", 300L, "RF1")).thenReturn("F1");
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(freeze);
        RefundService service = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper,
                tradeQueryApi, List.of(adapter), template, objectMapper, notifyProvider(),
                riskProvider(), provider, governProvider(Long.MAX_VALUE), merchantProvider());

        RefundService.RefundView view = service.execute("T0001", "RF1", "U2");

        assertThat(view.status()).isEqualTo("SUCCESS");
        verify(freeze).freeze("T0001", "M0001", 300L, "RF1");
        verify(freeze).settle("T0001", "M0001", 300L, "RF1");
    }

    @SuppressWarnings("unchecked")
    @org.junit.jupiter.api.Test
    void execute_rejects_refund_when_payment_not_posted() {
        RefundOrderPO po = new RefundOrderPO();
        po.refundNo = "RF1";
        po.outRefundNo = "OUT1";
        po.payNo = "PAY1";
        po.tenantId = "T0001";
        po.amount = 300L;
        po.status = "APPROVING";
        po.approvedBy = "U1";
        when(refundMapper.selectOne(any())).thenReturn(po);
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        com.pay.milipay.contracts.settle.AccountFreezeApi freeze =
                mock(com.pay.milipay.contracts.settle.AccountFreezeApi.class);
        when(freeze.paymentPosted("T0001", "PAY1")).thenReturn(java.util.Optional.of(false));
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(freeze);
        RefundService service = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper,
                tradeQueryApi, List.of(adapter), template, objectMapper, notifyProvider(),
                riskProvider(), provider, governProvider(Long.MAX_VALUE), merchantProvider());

        assertThatThrownBy(() -> service.execute("T0001", "RF1", "U2"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("支付尚未入账");
        verify(freeze, never()).freeze(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
        verify(freeze, never()).settle(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
    }

    @SuppressWarnings("unchecked")
    @Test
    void concurrent_style_second_execute_cannot_freeze_or_call_channel_again() {
        RefundOrderPO po = new RefundOrderPO();
        po.refundNo = "RF1"; po.outRefundNo = "OUT1"; po.payNo = "PAY1";
        po.tenantId = "T0001"; po.amount = 300L; po.status = "APPROVING"; po.approvedBy = "U1";
        when(refundMapper.selectOne(any())).thenReturn(po);
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        ChannelAdapter channel = mock(ChannelAdapter.class);
        when(channel.channelCode()).thenReturn("WXPAY");
        when(channel.ready()).thenReturn(true);
        when(channel.refund(any())).thenReturn(ChannelState.SUCCESS);
        com.pay.milipay.contracts.settle.AccountFreezeApi freeze =
                mock(com.pay.milipay.contracts.settle.AccountFreezeApi.class);
        when(freeze.freeze(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any())).thenReturn("F1");
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi> fp =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(fp.getIfAvailable()).thenReturn(freeze);
        RefundService service = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper,
                tradeQueryApi, List.of(channel), template, objectMapper, notifyProvider(),
                riskProvider(), fp, governProvider(Long.MAX_VALUE), merchantProvider());

        service.execute("T0001", "RF1", "U2");
        assertThatThrownBy(() -> service.execute("T0001", "RF1", "U3"))
                .isInstanceOf(BizException.class);

        verify(freeze, org.mockito.Mockito.times(1)).freeze(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
        verify(channel, org.mockito.Mockito.times(1)).refund(any());
    }

    @Test
    void refund_execute_rejects_same_approver_and_executor() {
        RefundOrderPO po = new RefundOrderPO();
        po.refundNo = "RF1";
        po.status = "APPROVING";
        po.approvedBy = "U1";
        when(refundMapper.selectOne(any())).thenReturn(po);
        assertThatThrownBy(() -> service().execute("T0001", "RF1", "U1"))
                .isInstanceOf(BizException.class);
    }

    @Test
    void request_beyond_refundable_base_is_rejected() {
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        RefundOrderPO occupied = new RefundOrderPO();
        occupied.amount = 900L;
        when(refundMapper.selectList(any())).thenReturn(List.of(occupied));

        assertThatThrownBy(() -> service().apply(command(200)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("可退");
        verify(refundMapper, never()).insert(any(com.pay.milipay.reverse.repository.model.RefundOrderPO.class));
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
        RefundService s = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper, tradeQueryApi,
                List.of(processing), template, objectMapper,
                notifyProvider(), riskProvider(), freezeProvider(),
                governProvider(Long.MAX_VALUE), merchantProvider());

        RefundService.RefundView view = s.apply(command(100));

        assertThat(view.status()).isEqualTo("PROCESSING");
        verify(tradeQueryApi, never()).markRefunded(any(), any(), anyBoolean());
    }

    @Test
    void success_refund_freezes_then_settles() {
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        com.pay.milipay.contracts.settle.AccountFreezeApi freezeApi =
                mock(com.pay.milipay.contracts.settle.AccountFreezeApi.class);
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi> freezeProvider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(freezeProvider.getIfAvailable()).thenReturn(freezeApi);
        java.util.concurrent.atomic.AtomicReference<RefundOrderPO> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        when(refundMapper.selectOne(any())).thenAnswer(inv -> stored.get());
        doAnswer(inv -> {
            stored.set(inv.getArgument(0));
            return 1;
        }).when(refundMapper).insert(any(com.pay.milipay.reverse.repository.model.RefundOrderPO.class));

        RefundService s = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper, tradeQueryApi,
                List.of(adapter), template, objectMapper,
                notifyProvider(), riskProvider(), freezeProvider,
                governProvider(Long.MAX_VALUE), merchantProvider());
        s.apply(command(100));

        verify(freezeApi).freeze(org.mockito.ArgumentMatchers.eq("T0001"),
                org.mockito.ArgumentMatchers.eq("M0001"), org.mockito.ArgumentMatchers.eq(100L),
                org.mockito.ArgumentMatchers.anyString());
        verify(freezeApi).settle(org.mockito.ArgumentMatchers.eq("T0001"),
                org.mockito.ArgumentMatchers.eq("M0001"), org.mockito.ArgumentMatchers.eq(100L),
                org.mockito.ArgumentMatchers.anyString());
        verify(freezeApi, never()).release(any(), any(), org.mockito.ArgumentMatchers.anyLong(), any());
    }

    @Test
    void refund_reverses_split_before_channel_refund() {
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        java.util.concurrent.atomic.AtomicReference<RefundOrderPO> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        when(refundMapper.selectOne(any())).thenAnswer(inv -> stored.get());
        doAnswer(inv -> {
            stored.set(inv.getArgument(0));
            return 1;
        }).when(refundMapper).insert(any(com.pay.milipay.reverse.repository.model.RefundOrderPO.class));
        RefundService s = service();
        com.pay.milipay.contracts.settle.SplitReverseApi split =
                mock(com.pay.milipay.contracts.settle.SplitReverseApi.class);
        org.springframework.test.util.ReflectionTestUtils.setField(s, "splitReverseApi", split);

        s.apply(command(100));

        verify(split).reverseForRefund(org.mockito.ArgumentMatchers.eq("T0001"),
                org.mockito.ArgumentMatchers.eq("PAY1"), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void over_auto_approve_limit_stays_applied_and_skips_channel() {
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        java.util.concurrent.atomic.AtomicReference<RefundOrderPO> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        when(refundMapper.selectOne(any())).thenAnswer(inv -> stored.get());
        doAnswer(inv -> {
            stored.set(inv.getArgument(0));
            return 1;
        }).when(refundMapper).insert(any(com.pay.milipay.reverse.repository.model.RefundOrderPO.class));
        ChannelAdapter mockAdapter = mock(ChannelAdapter.class);
        when(mockAdapter.channelCode()).thenReturn("WXPAY");
        when(mockAdapter.ready()).thenReturn(true);
        when(mockAdapter.refund(any())).thenReturn(ChannelState.SUCCESS);

        RefundService s = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper, tradeQueryApi,
                List.of(mockAdapter), template, objectMapper,
                notifyProvider(), riskProvider(), freezeProvider(),
                governProvider(100), merchantProvider());

        RefundService.RefundView view = s.apply(command(200));

        assertThat(view.status()).isEqualTo("APPLIED");
        verify(mockAdapter, never()).refund(any());
    }

    @Test
    void refund_query_never_uses_payment_query_to_converge_refund() {
        RefundOrderPO pending = new RefundOrderPO();
        pending.refundNo = "RF1";
        pending.outRefundNo = "OUT1";
        pending.payNo = "PAY1";
        pending.tenantId = "T0001";
        pending.amount = 100L;
        pending.status = "PROCESSING";
        pending.createdAt = java.time.LocalDateTime.now().minusHours(1);
        when(refundMapper.selectList(any())).thenReturn(List.of(pending));
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));

        ChannelAdapter paySaysSuccess = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.SUCCESS; }
            // 支付查单返回 SUCCESS，但退款查单未实现 → 必须保持冻结，不得收敛退款
            @Override public ChannelState query(QueryCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
        };
        RefundService s = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper, tradeQueryApi,
                List.of(paySaysSuccess), template, objectMapper,
                notifyProvider(), riskProvider(), freezeProvider(),
                governProvider(Long.MAX_VALUE), merchantProvider());

        int converged = s.queryPending(java.time.LocalDateTime.now().minusMinutes(30));

        assertThat(converged).isZero();
        assertThat(pending.status).isEqualTo("PROCESSING");
        verify(tradeQueryApi, never()).markRefunded(any(), any(), anyBoolean());
    }

    @Test
    void refund_query_converges_when_channel_returns_refund_success() {
        RefundOrderPO pending = new RefundOrderPO();
        pending.refundNo = "RF1";
        pending.outRefundNo = "OUT1";
        pending.payNo = "PAY1";
        pending.tenantId = "T0001";
        pending.amount = 100L;
        pending.status = "PROCESSING";
        pending.createdAt = java.time.LocalDateTime.now().minusHours(1);
        when(refundMapper.selectList(any())).thenReturn(List.of(pending));
        when(refundMapper.selectOne(any())).thenReturn(pending);
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        com.pay.milipay.contracts.settle.AccountFreezeApi freezeApi =
                mock(com.pay.milipay.contracts.settle.AccountFreezeApi.class);
        @SuppressWarnings("unchecked")
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi>
                freezeProvider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(freezeProvider.getIfAvailable()).thenReturn(freezeApi);
        ChannelAdapter refundSaysSuccess = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState refundQuery(RefundQueryCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
        };
        RefundService s = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper, tradeQueryApi,
                List.of(refundSaysSuccess), template, objectMapper,
                notifyProvider(), riskProvider(), freezeProvider,
                governProvider(Long.MAX_VALUE), merchantProvider());

        int converged = s.queryPending(java.time.LocalDateTime.now().minusMinutes(30));

        assertThat(converged).isEqualTo(1);
        assertThat(pending.status).isEqualTo("SUCCESS");
        verify(freezeApi).settle(org.mockito.ArgumentMatchers.eq("T0001"),
                org.mockito.ArgumentMatchers.eq("M0001"), org.mockito.ArgumentMatchers.eq(100L),
                org.mockito.ArgumentMatchers.eq("RF1"));
    }

    @Test
    void refund_query_unknown_after_three_attempts_moves_to_manual_and_keeps_frozen() {
        RefundOrderPO pending = new RefundOrderPO();
        pending.refundNo = "RF1";
        pending.outRefundNo = "OUT1";
        pending.payNo = "PAY1";
        pending.tenantId = "T0001";
        pending.amount = 100L;
        pending.status = "PROCESSING";
        pending.createdAt = java.time.LocalDateTime.now().minusHours(1);
        when(refundMapper.selectList(any())).thenReturn(List.of(pending));
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        ChannelAdapter unknown = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState refundQuery(RefundQueryCommand command) { return ChannelState.UNKNOWN; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
        };
        RefundService s = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper, tradeQueryApi,
                List.of(unknown), template, objectMapper,
                notifyProvider(), riskProvider(), freezeProvider(),
                governProvider(Long.MAX_VALUE), merchantProvider());
        java.time.LocalDateTime cutoff = java.time.LocalDateTime.now().minusMinutes(30);

        s.queryPending(cutoff);
        s.queryPending(cutoff);
        s.queryPending(cutoff);

        assertThat(pending.status).isEqualTo("PROCESSING");
        assertThat(pending.queryCount).isEqualTo(3);
        assertThat(pending.manualRequired).isEqualTo(1);
    }

    @Test
    void legal_hold_blocks_refund_before_channel_call() {
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(pay("SUCCESS", 1000)));
        com.pay.milipay.contracts.risk.RiskApi risk = mock(com.pay.milipay.contracts.risk.RiskApi.class);
        when(risk.underLegalHold(any(com.pay.milipay.contracts.risk.RiskApi.HoldScope.class))).thenReturn(true);
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.risk.RiskApi> provider =
                mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(risk);
        RefundService s = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper, tradeQueryApi,
                List.of(adapter), template, objectMapper,
                mock(org.springframework.beans.factory.ObjectProvider.class), provider,
                mock(org.springframework.beans.factory.ObjectProvider.class),
                governProvider(Long.MAX_VALUE), merchantProvider());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> s.apply(command(100)))
                .isInstanceOf(com.pay.milipay.common.error.BizException.class)
                .hasMessageContaining("司法保全");
        verify(refundMapper, never()).insert(any(RefundOrderPO.class));
    }
}
