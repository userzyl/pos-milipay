package com.pay.milipay.trade.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pay.milipay.contracts.trade.PartnerSummaryApi;
import com.pay.milipay.trade.repository.AbnormalOrderRepository;
import com.pay.milipay.trade.repository.PayOrderRepository;
import com.pay.milipay.trade.repository.Query;
import com.pay.milipay.trade.repository.model.PayOrderPO;
import com.pay.milipay.trade.service.impl.PartnerSummaryServiceImpl;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** B3C-P2-1/P3-1：账期按 paid_at；异常只取同月成功单；tenant 隔离与状态过滤。 */
class PartnerSummaryServiceTest {

    private final PayOrderRepository orderRepository = mock(PayOrderRepository.class);
    private final AbnormalOrderRepository abnormalRepository = mock(AbnormalOrderRepository.class);

    @Test
    void summarizeUsesPaidAtAndOnlySuccessPayNosForAbnormal() {
        PayOrderPO success = order("P1", "M1", "SUCCESS", 1000L);
        PayOrderPO refunded = order("P2", "M2", "REFUNDED", 500L);
        PayOrderPO failed = order("P3", "M1", "FAILED", 900L);
        when(orderRepository.selectList(any())).thenReturn(List.of(success, refunded, failed));
        when(abnormalRepository.selectCount(any())).thenReturn(1L);

        PartnerSummaryApi.TradeSummary summary = new PartnerSummaryServiceImpl(
                orderRepository, abnormalRepository).summarize("t1", List.of("M1", "M2"),
                LocalDateTime.of(2026, 12, 1, 0, 0), LocalDateTime.of(2027, 1, 1, 0, 0));

        assertThat(summary.successAmountFen()).isEqualTo(1500L);
        assertThat(summary.successCount()).isEqualTo(2);
        assertThat(summary.abnormalPending()).isEqualTo(1);

        ArgumentCaptor<Query> orderQuery = ArgumentCaptor.forClass(Query.class);
        verify(orderRepository).selectList(orderQuery.capture());
        assertThat(orderQuery.getValue().getSqlSegment())
                .contains("tenant_id", "mch_no", "paid_at")
                .doesNotContain("created_at");

        ArgumentCaptor<Query> abnormalQuery = ArgumentCaptor.forClass(Query.class);
        verify(abnormalRepository).selectCount(abnormalQuery.capture());
        assertThat(abnormalQuery.getValue().getSqlSegment())
                .contains("pay_no", "status")
                .doesNotContain("PAID");
        assertThat(abnormalQuery.getValue().toWrapper().getParamNameValuePairs().values())
                .contains("t1", "P1", "P2", "OPEN", "HANDLING")
                .doesNotContain("P3", "PAID");
    }

    @Test
    void blankTenantOrEmptyMerchantsReturnsZeroWithoutQueries() {
        PartnerSummaryServiceImpl service = new PartnerSummaryServiceImpl(
                orderRepository, abnormalRepository);

        assertThat(service.summarize(" ", List.of("M1"),
                LocalDateTime.now(), LocalDateTime.now()).successCount()).isZero();
        assertThat(service.summarize("t1", List.of(),
                LocalDateTime.now(), LocalDateTime.now()).abnormalPending()).isZero();
        verifyNoInteractions(orderRepository, abnormalRepository);
    }

    private static PayOrderPO order(String payNo, String mchNo, String status, long amount) {
        PayOrderPO po = new PayOrderPO();
        po.payNo = payNo;
        po.tenantId = "t1";
        po.mchNo = mchNo;
        po.status = status;
        po.amount = amount;
        po.paidAt = LocalDateTime.of(2026, 12, 10, 12, 0);
        return po;
    }
}
