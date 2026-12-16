package com.pay.milipay.trade.service;

import com.pay.milipay.trade.*;
import com.pay.milipay.trade.service.*;
import com.pay.milipay.trade.repository.*;
import com.pay.milipay.trade.repository.model.*;

import com.pay.milipay.trade.service.impl.TradeCallbackServiceImpl;

import com.pay.milipay.trade.service.impl.AbnormalPoolServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.merchant.AppCredentialApi;
import com.pay.milipay.trade.repository.model.AbnormalOrderPO;
import com.pay.milipay.trade.repository.model.PayOrderPO;
import com.pay.milipay.trade.repository.AbnormalOrderRepository;
import com.pay.milipay.trade.repository.CallbackRecordRepository;
import com.pay.milipay.trade.repository.PayOrderRepository;
import com.pay.milipay.trade.repository.PayOrderTraceRepository;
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
    @Mock private PayOrderRepository orderMapper;
    @Mock private PayOrderTraceRepository traceMapper;
    @Mock private CallbackRecordRepository callbackMapper;
    @Mock private AbnormalOrderRepository abnormalMapper;

    private TradeCallbackService service;
    @SuppressWarnings("unchecked")
    private final org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.notify.NotifyApi>
            notifyProvider = mock(org.springframework.beans.factory.ObjectProvider.class);

    @BeforeEach
    void setUp() {
        TransactionTemplate template = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> c =
                    inv.getArgument(0);
            c.accept(null);
            return null;
        }).when(template).executeWithoutResult(any());
        service = new TradeCallbackServiceImpl(appApi, orderMapper, traceMapper, callbackMapper,
                new AbnormalPoolServiceImpl(abnormalMapper), template, notifyProvider);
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
        when(orderMapper.selectByTenantAndPayNo(any(), any())).thenReturn(order("PAYING"));

        assertThat(service.apply("T0001", "ALIPAY", "E1", "APP1", "OUT1", 1000, "SUCCESS")).isTrue();
        verify(traceMapper).insert(any(com.pay.milipay.trade.repository.model.PayOrderTracePO.class));
        org.mockito.ArgumentCaptor<PayOrderPO> captor =
                org.mockito.ArgumentCaptor.forClass(PayOrderPO.class);
        verify(orderMapper).update(captor.capture(), any());
        // V-15：成功回调必须落库实付金额，退款基数据此计算。
        assertThat(captor.getValue().paidAmount).isEqualTo(1000L);
        verify(callbackMapper).insert(any(com.pay.milipay.trade.repository.model.CallbackRecordPO.class));
        org.mockito.ArgumentCaptor<com.pay.milipay.trade.repository.model.CallbackRecordPO> recCaptor =
                org.mockito.ArgumentCaptor.forClass(
                        com.pay.milipay.trade.repository.model.CallbackRecordPO.class);
        verify(callbackMapper).insert(recCaptor.capture());
        // 冲突一（走 A）：callback_no 必须 32 位，与 26 T-41 VARCHAR(32) 对齐。
        assertThat(recCaptor.getValue().callbackNo).hasSize(32);
    }

    @Test
    void amount_mismatch_is_recorded_and_not_converged() {
        when(orderMapper.selectByTenantAndPayNo(any(), any())).thenReturn(order("PAYING"));

        assertThat(service.apply("T0001", "ALIPAY", "E2", "APP1", "OUT1", 900, "SUCCESS")).isFalse();
        verify(orderMapper, org.mockito.Mockito.never()).update(any(), any());
    }

    @Test
    void duplicate_event_is_ignored() {
        com.pay.milipay.trade.repository.model.CallbackRecordPO rec =
                new com.pay.milipay.trade.repository.model.CallbackRecordPO();
        when(callbackMapper.selectOne(any())).thenReturn(rec);

        assertThat(service.apply("T0001", "ALIPAY", "E1", "APP1", "OUT1", 1000, "SUCCESS")).isTrue();
        verify(orderMapper, org.mockito.Mockito.never()).update(any(), any());
    }

    @Test
    void unknown_status_opens_abnormal_pool() {
        when(orderMapper.selectByTenantAndPayNo(any(), any())).thenReturn(order("PAYING"));
        when(abnormalMapper.selectOne(any())).thenReturn(null);

        service.apply("T0001", "ALIPAY", "E3", "APP1", "OUT1", 1000, "UNKNOWN");
        verify(abnormalMapper).insert(any(AbnormalOrderPO.class));
    }

    /**
     * P0-B 回归：回调收敛段在 systemActAs(tenantId, MERCHANT) 主体下执行的
     * callback_record / abnormal_order 查询必须显式携带 tenant_id 谓词，
     * 否则 pay.isolation.enforce=true 时闸四按"缺谓词"拒绝（全部回调 500）。
     */
    @Test
    void convergence_queries_carry_tenant_predicate() {
        when(orderMapper.selectByTenantAndPayNo(any(), any())).thenReturn(order("PAYING"));
        when(abnormalMapper.selectOne(any())).thenReturn(null);

        service.apply("T0001", "ALIPAY", "E10", "APP1", "OUT1", 1000, "UNKNOWN");

        // 幂等查询：callback_record 按 tenant_id + callback_no 定位
        org.mockito.ArgumentCaptor<Query<CallbackRecordPO>> cbCaptor =
                org.mockito.ArgumentCaptor.forClass(Query.class);
        verify(callbackMapper).selectOne(cbCaptor.capture());
        assertThat(cbCaptor.getValue().getSqlSegment().toLowerCase())
                .contains("tenant_id").contains("callback_no");
        assertThat(cbCaptor.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("T0001");

        // 异常池查询：abnormal_order 按 tenant_id + pay_no + pool_type 定位
        org.mockito.ArgumentCaptor<Query<AbnormalOrderPO>> abCaptor =
                org.mockito.ArgumentCaptor.forClass(Query.class);
        verify(abnormalMapper).selectOne(abCaptor.capture());
        assertThat(abCaptor.getValue().getSqlSegment().toLowerCase())
                .contains("tenant_id").contains("pay_no").contains("pool_type");
        assertThat(abCaptor.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("T0001");
    }

    @Test
    void callback_locates_order_by_pay_no_not_channel_app_id() {
        when(orderMapper.selectByTenantAndPayNo(any(), any())).thenReturn(order("PAYING"));

        // 渠道回传 appid 是通道 AppID，不是平台 app_id；out_trade_no 是平台 payNo。
        assertThat(service.apply("T0001", "WXPAY", "E9", "WX_CHANNEL_APPID", "PAY1", 1000, "SUCCESS"))
                .isTrue();
        verify(appApi, org.mockito.Mockito.never()).find(any());
        verify(orderMapper).update(any(), any());
    }

    @Test
    void expired_abnormal_order_resolves_as_ignored_not_closed() {
        AbnormalOrderPO po = new AbnormalOrderPO();
        po.payNo = "PAY1";
        po.status = "OPEN";
        po.deadlineAt = LocalDateTime.now().minusHours(1);
        when(abnormalMapper.selectList(any())).thenReturn(List.of(po));

        assertThat(new AbnormalPoolServiceImpl(abnormalMapper).autoCloseExpired(LocalDateTime.now()))
                .isEqualTo(1);
        // 00 §2 / 04 §6.3：24h 只能到 RESOLVED+IGNORED，CLOSED 必须显式关闭
        assertThat(po.status).isEqualTo("RESOLVED");
        assertThat(po.resolution).isEqualTo("IGNORED");
    }

    // ------------------------------------------------------------------
    // S05 / 09 §9.5"两单同成功"：本地失败/关闭 × 渠道迟到成功
    // 如实入账（补 PAY_IN，独立幂等键）+ 异常池 DUPLICATE_PAID + payment.duplicate_paid；
    // 不自动退款、订单保持既有终态不翻转。
    // ------------------------------------------------------------------

    @Test
    void lateSuccessOnFailedOrder_postsInboundOpensDuplicatePoolAndPublishes() {
        PayOrderPO failed = order("FAILED");
        failed.mchNo = "M0001";
        failed.channelCode = "WXPAY";
        when(orderMapper.selectByTenantAndPayNo(any(), any())).thenReturn(failed);
        when(abnormalMapper.selectOne(any())).thenReturn(null);
        com.pay.milipay.contracts.settle.PaymentInboundApi inbound =
                mock(com.pay.milipay.contracts.settle.PaymentInboundApi.class);
        when(inbound.postChannelInboundForAbnormal(any(), any(), any(), anyLong())).thenReturn(true);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "paymentInboundApi", inbound);
        com.pay.milipay.contracts.notify.NotifyApi notifyApi =
                mock(com.pay.milipay.contracts.notify.NotifyApi.class);
        when(notifyProvider.getIfAvailable()).thenReturn(notifyApi);

        assertThat(service.apply("T0001", "ALIPAY", "E20", "APP1", "OUT1", 1000, "SUCCESS")).isTrue();

        // 如实入账：按渠道实收金额补 PAY_IN（独立幂等键，重复回调不重复记账）
        verify(inbound).postChannelInboundForAbnormal("T0001", "M0001", "PAY1", 1000L);
        // 异常池 DUPLICATE_PAID（带渠道实收金额）
        org.mockito.ArgumentCaptor<AbnormalOrderPO> poolCaptor =
                org.mockito.ArgumentCaptor.forClass(AbnormalOrderPO.class);
        verify(abnormalMapper).insert(poolCaptor.capture());
        assertThat(poolCaptor.getValue().poolType).isEqualTo("DUPLICATE_PAID");
        assertThat(poolCaptor.getValue().channelAmount).isEqualTo(1000L);
        // 发布 payment.duplicate_paid outbox 事件
        org.mockito.ArgumentCaptor<com.pay.milipay.contracts.notify.NotifyApi.NotifyEvent> eventCaptor =
                org.mockito.ArgumentCaptor.forClass(com.pay.milipay.contracts.notify.NotifyApi.NotifyEvent.class);
        verify(notifyApi).publish(eventCaptor.capture());
        assertThat(eventCaptor.getValue().eventType()).isEqualTo("payment.duplicate_paid");
        // 订单保持既有终态不翻转；不自动退款（不发布 payment.failed 之外的收敛事件）
        verify(orderMapper, org.mockito.Mockito.never()).update(any(), any());
        verify(traceMapper, org.mockito.Mockito.never()).insert(any(PayOrderTracePO.class));
    }

    /** 补单矩阵 #4（成功 × 失败）：不改状态 + STATUS_CONFLICT 池，不做补入账。 */
    @Test
    void lateFailureOnSuccessOrder_staysStatusConflictWithoutInbound() {
        PayOrderPO paid = order("SUCCESS");
        paid.mchNo = "M0001";
        when(orderMapper.selectByTenantAndPayNo(any(), any())).thenReturn(paid);
        when(abnormalMapper.selectOne(any())).thenReturn(null);
        com.pay.milipay.contracts.settle.PaymentInboundApi inbound =
                mock(com.pay.milipay.contracts.settle.PaymentInboundApi.class);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "paymentInboundApi", inbound);

        assertThat(service.apply("T0001", "ALIPAY", "E21", "APP1", "OUT1", 1000, "FAILED")).isTrue();

        verify(inbound, org.mockito.Mockito.never())
                .postChannelInboundForAbnormal(any(), any(), any(), anyLong());
        org.mockito.ArgumentCaptor<AbnormalOrderPO> poolCaptor =
                org.mockito.ArgumentCaptor.forClass(AbnormalOrderPO.class);
        verify(abnormalMapper).insert(poolCaptor.capture());
        assertThat(poolCaptor.getValue().poolType).isEqualTo("STATUS_CONFLICT");
        verify(orderMapper, org.mockito.Mockito.never()).update(any(), any());
    }

    /** S06：关单/撤销失败计数（PAY_CLOSE_FAIL 池单 query_count 递增）与重试耗尽判定。 */
    @Test
    void closeFailureCountingInAbnormalPool() {
        AbnormalPoolServiceImpl pool = new AbnormalPoolServiceImpl(abnormalMapper);
        java.util.concurrent.atomic.AtomicReference<AbnormalOrderPO> stored =
                new java.util.concurrent.atomic.AtomicReference<>();
        when(abnormalMapper.selectOne(any())).thenAnswer(inv -> stored.get());
        doAnswer(inv -> {
            AbnormalOrderPO po = inv.getArgument(0);
            po.id = 1L;
            po.tenantId = "T0001";
            stored.set(po);
            return 1;
        }).when(abnormalMapper).insert(any(AbnormalOrderPO.class));

        assertThat(pool.bumpCloseFailure("T0001", "PAY1", "渠道未确认未支付")).isEqualTo(1);
        assertThat(pool.bumpCloseFailure("T0001", "PAY1", "渠道未确认未支付")).isEqualTo(2);
        assertThat(pool.bumpCloseFailure("T0001", "PAY1", "渠道未确认未支付")).isEqualTo(3);
        assertThat(stored.get().queryCount).isEqualTo(3);
        org.mockito.ArgumentCaptor<com.pay.milipay.trade.repository.Query<AbnormalOrderPO>> qCaptor =
                org.mockito.ArgumentCaptor.forClass(com.pay.milipay.trade.repository.Query.class);
        verify(abnormalMapper, org.mockito.Mockito.atLeastOnce()).selectOne(qCaptor.capture());
        assertThat(qCaptor.getValue().getSqlSegment().toLowerCase()).contains("tenant_id");
    }
}
