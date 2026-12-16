package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.govern.CancellationGateApi;
import com.pay.milipay.contracts.merchant.MerchantQueryApi;
import com.pay.milipay.contracts.reverse.ReverseQueryApi;
import com.pay.milipay.contracts.risk.RiskApi;
import com.pay.milipay.contracts.settle.SettleApi;
import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.govern.service.impl.CancellationGateServiceImpl;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** P0-14 / P0-22：六闸必须跨域查库求值，任一域缺失或异常都 fail-closed。 */
class CancellationGateServiceImplTest {

    private TradeQueryApi trade;
    private ReverseQueryApi reverse;
    private SettleApi settle;
    private RiskApi risk;
    private MerchantQueryApi merchant;
    private CancellationGateApi service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        trade = mock(TradeQueryApi.class);
        reverse = mock(ReverseQueryApi.class);
        settle = mock(SettleApi.class);
        risk = mock(RiskApi.class);
        merchant = mock(MerchantQueryApi.class);
        service = new CancellationGateServiceImpl(
                provider(trade), provider(reverse), provider(settle), provider(risk), provider(merchant));
    }

    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    @Test
    void allGatesPassWhenNothingIsOpen() {
        CancellationGateApi.Verdict verdict = service.evaluate(
                CancellationGateApi.SUBJECT_MCH, "T1", "M1");

        assertThat(verdict.allowed()).isTrue();
        assertThat(verdict.gates()).hasSize(6);
        assertThat(verdict.summary()).isEqualTo("六闸全部通过");
        verify(trade).countInFlight("T1", "M1");
        verify(settle).countUnpaidProfit("T1", "M1");
    }

    @Test
    void unsettledPaymentFailsGateOne() {
        when(trade.countInFlight("T1", "M1")).thenReturn(2L);

        CancellationGateApi.Verdict verdict = service.evaluate(
                CancellationGateApi.SUBJECT_MCH, "T1", "M1");

        assertThat(verdict.allowed()).isFalse();
        assertThat(verdict.summary()).contains("无未收敛支付").contains("2 笔");
    }

    @Test
    void missingDomainApiFailsClosed() {
        ObjectProvider<ReverseQueryApi> missing = mock(ObjectProvider.class);
        when(missing.getIfAvailable()).thenReturn(null);
        service = new CancellationGateServiceImpl(
                provider(trade), missing, provider(settle), provider(risk), provider(merchant));

        CancellationGateApi.Verdict verdict = service.evaluate(
                CancellationGateApi.SUBJECT_MCH, "T1", "M1");

        assertThat(verdict.allowed()).isFalse();
        assertThat(verdict.summary()).contains("无未收敛退款").contains("未装配");
    }

    @Test
    void queryExceptionFailsClosed() {
        when(reverse.countUnsettledRefunds("T1", "M1")).thenThrow(new IllegalStateException("db down"));

        CancellationGateApi.Verdict verdict = service.evaluate(
                CancellationGateApi.SUBJECT_MCH, "T1", "M1");

        assertThat(verdict.allowed()).isFalse();
        assertThat(verdict.summary()).contains("查询异常");
    }

    @Test
    void legalHoldFailsGateFive() {
        when(risk.underLegalHold("T1", "MCH", "M1")).thenReturn(true);

        CancellationGateApi.Verdict verdict = service.evaluate(
                CancellationGateApi.SUBJECT_MCH, "T1", "M1");

        assertThat(verdict.allowed()).isFalse();
        assertThat(verdict.summary()).contains("司法保全");
    }

    @Test
    void tenantScopeCountsWholeTenant() {
        service.evaluate(CancellationGateApi.SUBJECT_TENANT, "T1", "T1");

        verify(trade).countInFlight("T1", null);
        verify(risk).underLegalHold("T1", "TENANT", "T1");
    }

    @Test
    void serviceProviderScopeAggregatesMerchants() {
        when(merchant.listBySp("SP1", "SP1")).thenReturn(List.of(
                new MerchantQueryApi.MerchantSnapshot("M1", "T1", "SP1", "ACTIVE", "INDIRECT", "C1", "L1"),
                new MerchantQueryApi.MerchantSnapshot("M2", "T2", "SP1", "ACTIVE", "INDIRECT", "C1", "L1")));

        service.evaluate(CancellationGateApi.SUBJECT_SP, "SP1", "SP1");

        verify(trade).countInFlight("T1", "M1");
        verify(trade).countInFlight("T2", "M2");
        verify(risk).underLegalHold("T1", "MCH", "M1");
    }

    @Test
    void unknownSubjectTypeFailsAllGates() {
        CancellationGateApi.Verdict verdict = service.evaluate("XX", "T1", "M1");

        assertThat(verdict.allowed()).isFalse();
        assertThat(verdict.gates()).allMatch(g -> !g.passed());
    }

    @Test
    void missingTenantFailsAllGates() {
        CancellationGateApi.Verdict verdict = service.evaluate(
                CancellationGateApi.SUBJECT_MCH, " ", "M1");

        assertThat(verdict.allowed()).isFalse();
    }
}
