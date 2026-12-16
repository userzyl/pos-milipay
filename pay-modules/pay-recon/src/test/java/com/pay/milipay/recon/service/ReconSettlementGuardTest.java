package com.pay.milipay.recon.service;

import com.pay.milipay.recon.*;
import com.pay.milipay.recon.service.*;
import com.pay.milipay.recon.repository.*;
import com.pay.milipay.recon.repository.model.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.pay.milipay.recon.repository.model.ReconBatchPO;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.ReconDetailRepository;
import com.pay.milipay.recon.repository.ReconDiffRepository;
import com.pay.milipay.recon.repository.ReconReadinessRepository;
import com.pay.milipay.recon.service.PriceTaxService;
import com.pay.milipay.recon.service.ReconSettlementGuard;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;

/** P1-9：无批次禁结算、未来日不阻断、应有渠道全集不漏检。 */
class ReconSettlementGuardTest {

    private final ReconBatchRepository batchMapper = mock(ReconBatchRepository.class);
    private final ReconDetailRepository detailMapper = mock(ReconDetailRepository.class);
    private final ReconDiffRepository diffMapper = mock(ReconDiffRepository.class);
    private final PriceTaxService priceTaxService = mock(PriceTaxService.class);
    private final ReconReadinessRepository readinessMapper = mock(ReconReadinessRepository.class);

    private ReconSettlementGuard guard() {
        when(diffMapper.selectCount(any())).thenReturn(0L);
        when(priceTaxService.countOpenFailure(any(), any())).thenReturn(0L);
        when(readinessMapper.findOnlineChannels()).thenReturn(List.of("WXPAY"));
        return new ReconSettlementGuard(batchMapper, detailMapper, diffMapper, priceTaxService,
                readinessMapper);
    }

    private ReconBatchPO batch(LocalDate date) {
        ReconBatchPO po = new ReconBatchPO();
        po.batchNo = "RB" + date;
        po.channelCode = "WXPAY";
        po.settleDate = date;
        po.status = "MATCHED";
        po.finishedAt = LocalDateTime.now();
        return po;
    }

    @Test
    void no_batches_with_trades_is_not_settleable() {
        when(batchMapper.selectList(any())).thenReturn(List.of());
        when(readinessMapper.countTenantTrades(any(), any(), any())).thenReturn(1L);

        var readability = guard().settlementReadiness("T1", "202612", null);

        assertThat(readability.batchCompleted()).isFalse();
    }

    @Test
    void no_batches_and_no_trades_may_settle_zero() {
        when(batchMapper.selectList(any())).thenReturn(List.of());
        when(readinessMapper.countTenantTrades(any(), any(), any())).thenReturn(0L);
        ReconSettlementGuard g = guard();
        when(readinessMapper.findOnlineChannels()).thenReturn(List.of());

        var readability = g.settlementReadiness("T1", "202612", null);

        assertThat(readability.batchCompleted()).isTrue();
    }

    @Test
    void expected_channel_without_any_batch_is_detected() {
        when(batchMapper.selectList(any())).thenReturn(List.of(
                batch(LocalDate.of(2026, 12, 1))));
        when(readinessMapper.countTenantTrades(any(), any(), any())).thenReturn(1L);
        when(readinessMapper.findOnlineChannels()).thenReturn(List.of("WXPAY", "ALIPAY"));

        var readability = guard().settlementReadiness("T1", "202612", null);

        assertThat(readability.batchCompleted()).isFalse();
    }

    @Test
    void future_dates_are_not_required_for_previous_month() {
        YearMonth month = YearMonth.of(2026, 11);
        List<ReconBatchPO> batches = new java.util.ArrayList<>();
        for (LocalDate d = month.atDay(1); !d.isAfter(month.atEndOfMonth()); d = d.plusDays(1)) {
            batches.add(batch(d));
        }
        when(batchMapper.selectList(any())).thenReturn(batches);
        when(readinessMapper.countTenantTrades(any(), any(), any())).thenReturn(10L);

        var readability = guard().settlementReadiness("T1", "202611", null);

        assertThat(readability.batchCompleted()).isTrue();
    }
}
