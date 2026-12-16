package com.pay.milipay.reverse.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.trade.TradeQueryApi;
import com.pay.milipay.reverse.repository.DisputeCaseRepository;
import com.pay.milipay.reverse.repository.RefundOrderRepository;
import com.pay.milipay.reverse.repository.model.DisputeCasePO;
import com.pay.milipay.reverse.repository.model.RefundOrderPO;
import com.pay.milipay.reverse.service.impl.ReverseGateQueryServiceImpl;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** P0-14 闸2/闸5：未收敛退款与未结争议的计数口径（无商户列，经支付单反查）。 */
class ReverseGateQueryServiceTest {

    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    private static RefundOrderPO refund(String payNo) {
        RefundOrderPO po = new RefundOrderPO();
        po.payNo = payNo;
        return po;
    }

    private static DisputeCasePO dispute(String payNo) {
        DisputeCasePO po = new DisputeCasePO();
        po.payNo = payNo;
        return po;
    }

    @Test
    void unsettledRefundsAreFilteredByMerchant() {
        RefundOrderRepository refunds = mock(RefundOrderRepository.class);
        when(refunds.selectList(any())).thenReturn(List.of(refund("P1"), refund("P2")));
        TradeQueryApi trade = mock(TradeQueryApi.class);
        when(trade.find("T1", "P1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("P1", "T1", "M1", "WXPAY", 100, 100, "SUCCESS")));
        when(trade.find("T1", "P2")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("P2", "T1", "M2", "WXPAY", 100, 100, "SUCCESS")));
        ReverseGateQueryServiceImpl service = new ReverseGateQueryServiceImpl(
                refunds, mock(DisputeCaseRepository.class), provider(trade));

        assertThat(service.countUnsettledRefunds("T1", "M1")).isEqualTo(1L);
        assertThat(service.countUnsettledRefunds("T1", null)).isEqualTo(2L);
    }

    @Test
    void openDisputesAreFilteredByMerchant() {
        DisputeCaseRepository disputes = mock(DisputeCaseRepository.class);
        when(disputes.selectList(any())).thenReturn(List.of(dispute("P1"), dispute("P2")));
        TradeQueryApi trade = mock(TradeQueryApi.class);
        when(trade.find("T1", "P1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("P1", "T1", "M1", "WXPAY", 100, 100, "SUCCESS")));
        when(trade.find("T1", "P2")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("P2", "T1", "M2", "WXPAY", 100, 100, "SUCCESS")));
        ReverseGateQueryServiceImpl service = new ReverseGateQueryServiceImpl(
                mock(RefundOrderRepository.class), disputes, provider(trade));

        assertThat(service.countOpenDisputes("T1", "M2")).isEqualTo(1L);
        assertThat(service.countOpenDisputes("T1", null)).isEqualTo(2L);
    }

    @Test
    void refundWithoutMerchantScopeNeedsNoTradeLookup() {
        RefundOrderRepository refunds = mock(RefundOrderRepository.class);
        when(refunds.selectList(any())).thenReturn(List.of(refund("P1")));
        ReverseGateQueryServiceImpl service = new ReverseGateQueryServiceImpl(
                refunds, mock(DisputeCaseRepository.class), provider(null));

        assertThat(service.countUnsettledRefunds("T1", null)).isEqualTo(1L);
    }

    // ---- S01：countUnfinishedRefundsBySource（号源维度，按 pay_no 反查原单 source_id） ----

    @Test
    void unfinishedRefundsBySourceFiltersViaPayNoLookup() {
        RefundOrderRepository refunds = mock(RefundOrderRepository.class);
        when(refunds.selectList(any())).thenReturn(List.of(refund("P1"), refund("P2")));
        TradeQueryApi trade = mock(TradeQueryApi.class);
        when(trade.findByPayNo("P1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("P1", "T1", "M1", "WXPAY", 100, 100, "PAYING",
                        "SRC1")));
        when(trade.findByPayNo("P2")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("P2", "T1", "M1", "WXPAY", 100, 100, "PAYING",
                        "SRC2")));
        ReverseGateQueryServiceImpl service = new ReverseGateQueryServiceImpl(
                refunds, mock(DisputeCaseRepository.class), provider(trade));

        assertThat(service.countUnfinishedRefundsBySource("SP1", "SRC1")).isEqualTo(1L);
    }

    @Test
    void unfinishedRefundsBySourceBlankSourceNoIsZero() {
        RefundOrderRepository refunds = mock(RefundOrderRepository.class);
        ReverseGateQueryServiceImpl service = new ReverseGateQueryServiceImpl(
                refunds, mock(DisputeCaseRepository.class), provider(null));

        assertThat(service.countUnfinishedRefundsBySource("SP1", " ")).isZero();
        verify(refunds, never()).selectList(any());
    }

    /** fail-closed：支付查询服务未装配时抛错，闸门侧据此拒绝停用。 */
    @Test
    void unfinishedRefundsBySourceFailsClosedWithoutTradeApi() {
        RefundOrderRepository refunds = mock(RefundOrderRepository.class);
        when(refunds.selectList(any())).thenReturn(List.of(refund("P1")));
        ReverseGateQueryServiceImpl service = new ReverseGateQueryServiceImpl(
                refunds, mock(DisputeCaseRepository.class), provider(null));

        assertThatThrownBy(() -> service.countUnfinishedRefundsBySource("SP1", "SRC1"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("未装配");
    }

    @Test
    void unfinishedRefundsBySourceIgnoresPayWithoutSource() {
        RefundOrderRepository refunds = mock(RefundOrderRepository.class);
        when(refunds.selectList(any())).thenReturn(List.of(refund("P1")));
        TradeQueryApi trade = mock(TradeQueryApi.class);
        // 原单历史无号源（sourceNo=null）：不计数
        when(trade.findByPayNo("P1")).thenReturn(Optional.of(
                new TradeQueryApi.PaySnapshot("P1", "T1", "M1", "WXPAY", 100, 100, "PAYING")));
        ReverseGateQueryServiceImpl service = new ReverseGateQueryServiceImpl(
                refunds, mock(DisputeCaseRepository.class), provider(trade));

        assertThat(service.countUnfinishedRefundsBySource("SP1", "SRC1")).isZero();
    }
}
