package com.pay.milipay.recon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.recon.entity.ReconBatchPO;
import com.pay.milipay.recon.entity.ReconDiffPO;
import com.pay.milipay.recon.mapper.ReconBatchMapper;
import com.pay.milipay.recon.mapper.ReconDetailMapper;
import com.pay.milipay.recon.mapper.ReconDiffMapper;
import com.pay.milipay.recon.mapper.ReconSummaryMapper;
import com.pay.milipay.recon.service.ReconService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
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
class ReconServiceTest {

    @Mock private ReconBatchMapper batchMapper;
    @Mock private ReconDetailMapper detailMapper;
    @Mock private ReconSummaryMapper summaryMapper;
    @Mock private ReconDiffMapper diffMapper;

    private ReconService service;

    @BeforeEach
    void setUp() {
        TransactionTemplate template = mock(TransactionTemplate.class);
        doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> c =
                    inv.getArgument(0);
            c.accept(null);
            return null;
        }).when(template).executeWithoutResult(any());
        service = new ReconService(batchMapper, detailMapper, summaryMapper, diffMapper, template);
    }

    private ReconService.Line line(String payNo, long amount, long fee, String status) {
        return new ReconService.Line("T0001", "M0001", payNo, "CH-" + payNo, amount, fee, status);
    }

    private ReconBatchPO batch(int round) {
        ReconBatchPO b = new ReconBatchPO();
        b.batchNo = "RB1";
        b.channelCode = "WXPAY";
        b.settleDate = LocalDate.of(2026, 12, 4);
        b.roundNo = round;
        b.operator = "SYSTEM";
        return b;
    }

    @Test
    void reconcile_classifies_match_amount_platform_only_and_channel_only() {
        when(batchMapper.selectOne(any())).thenReturn(batch(1));

        ReconBatchPO result = service.reconcile(new ReconService.ReconcileCommand("RB1",
                List.of(line("P1", 100, 1, "SUCCESS"), line("P2", 200, 2, "SUCCESS"),
                        line("P3", 300, 3, "SUCCESS")),
                List.of(line("P1", 100, 1, "SUCCESS"), line("P2", 190, 2, "SUCCESS"),
                        line("C4", 400, 4, "SUCCESS"))));

        assertThat(result.matchedCnt).isEqualTo(1);
        assertThat(result.diffCnt).isEqualTo(3); // P2 金额差、P3 平台单边、C4 渠道单边
        assertThat(result.status).isEqualTo("DIFF_PENDING");
        ArgumentCaptor<ReconDiffPO> captor = ArgumentCaptor.forClass(ReconDiffPO.class);
        verify(diffMapper, org.mockito.Mockito.times(3)).insert(captor.capture());
        assertThat(captor.getAllValues()).extracting(d -> d.diffType)
                .containsExactlyInAnyOrder("AMOUNT_DIFF", "PLATFORM_ONLY", "CHANNEL_ONLY");
        assertThat(captor.getAllValues()).allSatisfy(d -> assertThat(d.owner).isNull());
    }

    @Test
    void duplicate_batch_is_not_rerun_but_creates_next_round() {
        when(batchMapper.selectOne(any())).thenReturn(batch(1));

        ReconBatchPO next = service.nextRound("RB1");

        assertThat(next.roundNo).isEqualTo(2);
    }

    @Test
    void third_round_cannot_continue() {
        when(batchMapper.selectOne(any())).thenReturn(batch(3));

        assertThatThrownBy(() -> service.nextRound("RB1")).isInstanceOf(BizException.class);
    }

    @Test
    void expired_open_diff_is_closed_as_ignored() {
        ReconDiffPO diff = new ReconDiffPO();
        diff.diffNo = "DF1";
        diff.status = "OPEN";
        diff.deadlineAt = LocalDateTime.now().minusHours(1);
        when(diffMapper.selectList(any())).thenReturn(List.of(diff));

        int closed = service.autoCloseExpired(LocalDateTime.now());

        assertThat(closed).isEqualTo(1);
        assertThat(diff.status).isEqualTo("CLOSED");
        assertThat(diff.resolution).isEqualTo("IGNORED");
        verify(diffMapper).updateById(diff);
    }
}
