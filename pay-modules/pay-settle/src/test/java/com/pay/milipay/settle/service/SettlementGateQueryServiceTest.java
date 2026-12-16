package com.pay.milipay.settle.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.settle.repository.PayoutOrderRepository;
import com.pay.milipay.settle.repository.ProfitBillRepository;
import com.pay.milipay.settle.repository.SettleOrderRepository;
import com.pay.milipay.settle.repository.SplitOrderRepository;
import com.pay.milipay.settle.repository.model.PayoutOrderPO;
import com.pay.milipay.settle.repository.model.SettleOrderPO;
import com.pay.milipay.settle.repository.model.SplitOrderPO;
import com.pay.milipay.settle.service.impl.SettlementGateQueryServiceImpl;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** P0-14 闸3/4/6：未结分账、未发放分润、未结财务的计数口径。 */
class SettlementGateQueryServiceTest {

    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private static SplitOrderPO split(String payNo) {
        SplitOrderPO po = new SplitOrderPO();
        po.payNo = payNo;
        return po;
    }

    @Test
    void unsettledSplitsAreFilteredByMerchantThroughPayOrder() {
        SplitOrderRepository splitRepository = mock(SplitOrderRepository.class);
        when(splitRepository.selectList(any())).thenReturn(List.of(split("P1"), split("P2")));
        TradeQueryApi trade = mock(TradeQueryApi.class);
        when(trade.find("T1", "P1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("P1", "T1", "M1", "WXPAY", 100, 100, "SUCCESS")));
        when(trade.find("T1", "P2")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("P2", "T1", "M2", "WXPAY", 100, 100, "SUCCESS")));
        SettlementGateQueryServiceImpl service = new SettlementGateQueryServiceImpl(
                splitRepository, mock(ProfitBillRepository.class),
                mock(PayoutOrderRepository.class), mock(SettleOrderRepository.class),
                provider(trade));

        assertThat(service.countUnsettledSplits("T1", "M1")).isEqualTo(1L);
        assertThat(service.countUnsettledSplits("T1", null)).isEqualTo(2L);
    }

    @Test
    void unpaidProfitCountsPendingBills() {
        ProfitBillRepository profitRepository = mock(ProfitBillRepository.class);
        when(profitRepository.selectCount(any())).thenReturn(4L);
        SettlementGateQueryServiceImpl service = new SettlementGateQueryServiceImpl(
                mock(SplitOrderRepository.class), profitRepository,
                mock(PayoutOrderRepository.class), mock(SettleOrderRepository.class),
                provider(mock(TradeQueryApi.class)));

        assertThat(service.countUnpaidProfit("T1", "M1")).isEqualTo(4L);
    }

    @Test
    void financeCountsUnsettledPayoutsAndConfirmedSettleWithoutPaid() {
        PayoutOrderRepository payoutRepository = mock(PayoutOrderRepository.class);
        when(payoutRepository.selectCount(any())).thenReturn(2L, 0L);
        SettleOrderRepository settleRepository = mock(SettleOrderRepository.class);
        SettleOrderPO confirmed = new SettleOrderPO();
        confirmed.settleNo = "ST1";
        when(settleRepository.selectList(any())).thenReturn(List.of(confirmed));
        SettlementGateQueryServiceImpl service = new SettlementGateQueryServiceImpl(
                mock(SplitOrderRepository.class), mock(ProfitBillRepository.class),
                payoutRepository, settleRepository, provider(mock(TradeQueryApi.class)));

        assertThat(service.countUnsettledFinance("T1", "M1")).isEqualTo(3L);
    }

    @Test
    void confirmedSettleWithPaidPayoutIsCleared() {
        PayoutOrderRepository payoutRepository = mock(PayoutOrderRepository.class);
        when(payoutRepository.selectCount(any())).thenReturn(0L, 1L);
        SettleOrderRepository settleRepository = mock(SettleOrderRepository.class);
        SettleOrderPO confirmed = new SettleOrderPO();
        confirmed.settleNo = "ST1";
        when(settleRepository.selectList(any())).thenReturn(List.of(confirmed));
        SettlementGateQueryServiceImpl service = new SettlementGateQueryServiceImpl(
                mock(SplitOrderRepository.class), mock(ProfitBillRepository.class),
                payoutRepository, settleRepository, provider(mock(TradeQueryApi.class)));

        assertThat(service.countUnsettledFinance("T1", null)).isZero();
    }
}
