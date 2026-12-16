package com.pay.milipay.reverse.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.adapters.spi.ChannelAdapter;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.kernel.channel.ChannelState;
import com.pay.milipay.reverse.repository.ChargebackCaseRepository;
import com.pay.milipay.reverse.repository.RefundIdempotencyRepository;
import com.pay.milipay.reverse.repository.RefundOrderRepository;
import com.pay.milipay.reverse.repository.RefundOrderTraceRepository;
import com.pay.milipay.reverse.repository.model.ChargebackCasePO;
import com.pay.milipay.reverse.repository.model.RefundOrderPO;
import com.pay.milipay.reverse.service.impl.RefundServiceImpl;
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
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * §9.8：拒付不能用退款结案——存在未结拒付/争议时退款申请必须拒绝。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class RefundChargebackExclusionTest {

    @Mock private RefundOrderRepository refundMapper;
    @Mock private RefundOrderTraceRepository traceMapper;
    @Mock private RefundIdempotencyRepository idempotencyMapper;
    @Mock private TradeQueryApi tradeQueryApi;
    @Mock private ChargebackCaseRepository chargebackCaseRepository;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private RefundServiceImpl service;

    @BeforeEach
    void setUp() {
        TransactionTemplate template = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> c =
                    inv.getArgument(0);
            c.accept(null);
            return null;
        }).when(template).executeWithoutResult(any());
        ChannelAdapter adapter = new ChannelAdapter() {
            @Override public String channelCode() { return "WXPAY"; }
            @Override public Set<String> capabilities() { return Set.of(); }
            @Override public ChannelState pay(PayCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState query(QueryCommand command) { return ChannelState.PROCESSING; }
            @Override public ChannelState refund(RefundCommand command) { return ChannelState.SUCCESS; }
            @Override public ChannelState close(CloseCommand command) { return ChannelState.PROCESSING; }
        };
        service = new RefundServiceImpl(refundMapper, traceMapper, idempotencyMapper,
                tradeQueryApi, List.of(adapter), template, objectMapper,
                notifyProvider(), riskProvider(), freezeProvider(),
                governProvider(), merchantProvider());
        ReflectionTestUtils.setField(service, "chargebackCaseRepository", chargebackCaseRepository);
        when(refundMapper.selectOne(any())).thenReturn(null);
        when(refundMapper.selectList(any())).thenReturn(List.of());
        when(refundMapper.selectForUpdateByPayNo(any(), any())).thenReturn(List.of());
        when(refundMapper.sumOccupiedByPayNo(any(), any())).thenReturn(0L);
        when(tradeQueryApi.find("T0001", "PAY1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("PAY1", "T0001", "M0001", "WXPAY",
                        1000, 1000, "SUCCESS")));
        when(chargebackCaseRepository.selectCount(any())).thenReturn(1L);
    }

    @Test
    void refund_rejected_when_open_chargeback_exists() {
        assertThatThrownBy(() -> service.applyPending(new RefundService.ApplyCommand(
                "T0001", "PAY1", "OUT_RF1", 100, "USER", "U1", "WXPAY")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("拒付不能用退款结案");
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.notify.NotifyApi>
            notifyProvider() {
        return mock(org.springframework.beans.factory.ObjectProvider.class);
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.risk.RiskApi>
            riskProvider() {
        com.pay.milipay.contracts.risk.RiskApi risk =
                mock(com.pay.milipay.contracts.risk.RiskApi.class);
        when(risk.underLegalHold(any(com.pay.milipay.contracts.risk.RiskApi.HoldScope.class)))
                .thenReturn(false);
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.risk.RiskApi>
                provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(risk);
        return provider;
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.settle.AccountFreezeApi>
            freezeProvider() {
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
            governProvider() {
        com.pay.milipay.contracts.govern.GovernApi govern =
                mock(com.pay.milipay.contracts.govern.GovernApi.class);
        when(govern.refundAutoApproveLimitFen())
                .thenReturn(java.util.OptionalLong.of(Long.MAX_VALUE));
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
}
