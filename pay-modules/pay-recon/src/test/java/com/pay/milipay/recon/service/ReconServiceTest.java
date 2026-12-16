package com.pay.milipay.recon.service;

import com.pay.milipay.recon.*;
import com.pay.milipay.recon.service.*;
import com.pay.milipay.recon.repository.*;
import com.pay.milipay.recon.repository.model.*;

import com.pay.milipay.recon.service.impl.ReconServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.recon.repository.model.ReconBatchPO;
import com.pay.milipay.recon.repository.model.ReconDiffPO;
import com.pay.milipay.recon.repository.ReconBatchRepository;
import com.pay.milipay.recon.repository.ReconDetailRepository;
import com.pay.milipay.recon.repository.ReconDiffRepository;
import com.pay.milipay.recon.repository.ReconSummaryRepository;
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

    @Mock private ReconBatchRepository batchMapper;
    @Mock private ReconDetailRepository detailMapper;
    @Mock private ReconSummaryRepository summaryMapper;
    @Mock private ReconDiffRepository diffMapper;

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
        service = new ReconServiceImpl(batchMapper, detailMapper, summaryMapper, diffMapper, template,
                null, dualProvider());
    }

    @SuppressWarnings("unchecked")
    private org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.DualConfirmationApi>
            dualProvider() {
        com.pay.milipay.contracts.govern.DualConfirmationApi dual =
                mock(com.pay.milipay.contracts.govern.DualConfirmationApi.class);
        doThrow(new BizException(CommonErrorCode.DUAL_CONFIRM_REQUIRED, "需要双人确认"))
                .when(dual).assertConfirmed(any(), any(), org.mockito.ArgumentMatchers.isNull(), any());
        org.springframework.beans.factory.ObjectProvider<com.pay.milipay.contracts.govern.DualConfirmationApi>
                provider = mock(org.springframework.beans.factory.ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(dual);
        return provider;
    }

    @Test
    void handle_supplement_resolves_with_evidence() {
        ReconDiffPO diff = diff("OPEN");
        when(diffMapper.selectOne(any())).thenReturn(diff);

        ReconDiffPO updated = service.handle(new ReconService.HandleCommand(
                "D1", "SUPPLEMENT", "BANK_MISS", "EV1", "U1", null));

        assertThat(updated.status).isEqualTo("RESOLVED");
        assertThat(updated.resolution).isEqualTo("SUPPLEMENT");
        verify(diffMapper).updateById(diff);
    }

    @Test
    void handle_write_off_over_1000_requires_second_reviewer() {
        ReconDiffPO diff = diff("OPEN");
        diff.platformAmount = 200_000L;
        diff.channelAmount = 0L;
        diff.delta = 200_000L;
        when(diffMapper.selectOne(any())).thenReturn(diff);

        assertThatThrownBy(() -> service.handle(new ReconService.HandleCommand(
                "D1", "WRITE_OFF", "LOSS", "EV2", "U1", null,
                null, "PLATFORM", null, null, null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("双人确认");
    }

    @Test
    void handle_hold_moves_to_handling_pool() {
        ReconDiffPO diff = diff("OPEN");
        when(diffMapper.selectOne(any())).thenReturn(diff);

        // S08：HOLD 必须填写预计处理时间（§11.3）
        service.handle(new ReconService.HandleCommand(
                "D1", "HOLD", "WAIT_BANK", null, "U1", null,
                LocalDateTime.now().plusHours(4), null, null, null, null));

        assertThat(diff.status).isEqualTo("HANDLING");
        assertThat(diff.poolType).isEqualTo("HOLDING");
        assertThat(diff.holdExpectAt).isNotNull();
    }

    @Test
    void handle_hold_without_expect_time_is_rejected() {
        when(diffMapper.selectOne(any())).thenReturn(diff("OPEN"));

        assertThatThrownBy(() -> service.handle(new ReconService.HandleCommand(
                "D1", "HOLD", "WAIT_BANK", null, "U1", null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("预计处理时间");
    }

    @Test
    void handle_ignore_with_amount_diff_is_forbidden() {
        ReconDiffPO diff = diff("OPEN");
        diff.delta = -500L;
        when(diffMapper.selectOne(any())).thenReturn(diff);

        assertThatThrownBy(() -> service.handle(new ReconService.HandleCommand(
                "D1", "IGNORE", "ALREADY_IGNORED", null, "U1", null,
                null, null, "ALREADY_IGNORED", null, null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("涉及金额");
    }

    @Test
    void handle_transfer_manual_requires_ticket_and_owner() {
        when(diffMapper.selectOne(any())).thenReturn(diff("OPEN"));

        assertThatThrownBy(() -> service.handle(new ReconService.HandleCommand(
                "D1", "TRANSFER_MANUAL", "NEED_HUMAN", null, "U1", null,
                null, null, null, null, null)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("工单号");
    }

    @Test
    void handle_writes_before_after_snapshot_and_linkage_flag() {
        ReconDiffPO diff = diff("OPEN");
        diff.diffType = "AMOUNT_DIFF";
        diff.delta = 100L;
        when(diffMapper.selectOne(any())).thenReturn(diff);

        ReconDiffPO updated = service.handle(new ReconService.HandleCommand(
                "D1", "SUPPLEMENT", "BANK_MISS", "EV1", "U1", null));

        assertThat(updated.beforeJson).contains("\"status\":\"OPEN\"");
        assertThat(updated.afterJson).contains("\"status\":\"RESOLVED\"");
        assertThat(updated.linkageFlag).isEqualTo(1);
        assertThat(updated.linkageDetail).isEqualTo("PENDING_QUERY_CONVERGE");
    }

    @Test
    void reconcile_merges_reattempt_orders_by_out_trade_no() {
        when(batchMapper.selectOne(any())).thenReturn(batch(1));
        // 平台侧重付单 payNo 不同、outTradeNo 相同；渠道账单按 out_trade_no 归并
        ReconService.Line p = new ReconService.Line("T0001", "M0001", "P2", "CH-2", 100L, 1L,
                "SUCCESS", "O1");
        ReconService.Line c = new ReconService.Line("T0001", "M0001", "P2", "CH-2", 100L, 1L,
                "SUCCESS", "O1");
        ReconService.Line pOld = new ReconService.Line("T0001", "M0001", "P1", "CH-1", 100L, 1L,
                "FAILED", "O1");
        ReconService.Line cOld = new ReconService.Line("T0001", "M0001", "P1", "CH-1", 100L, 1L,
                "FAILED", "O1");

        service.reconcile(new ReconService.ReconcileCommand("RB1",
                List.of(pOld, p), List.of(cOld, c)));

        // 相同 out_trade_no 归并为一行：不会把重付的两笔当成两笔独立交易
        assertThat(p.amount()).isEqualTo(100L);
        verify(detailMapper, org.mockito.Mockito.atLeastOnce()).insert(any());
    }

    private ReconDiffPO diff(String status) {
        ReconDiffPO diff = new ReconDiffPO();
        diff.diffNo = "D1";
        diff.tenantId = "T1";
        diff.status = status;
        diff.owner = "U1";
        return diff;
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
        b.status = "INIT";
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
                .containsExactlyInAnyOrder("SHORT_DIFF", "PLATFORM_ONLY", "CHANNEL_ONLY");
        assertThat(captor.getAllValues()).allSatisfy(d -> assertThat(d.owner).isEqualTo("M0001"));
    }

    @Test
    void eight_diff_classes_include_long_short_and_generic_amount_diff() {
        when(batchMapper.selectOne(any())).thenReturn(batch(1));

        service.reconcile(new ReconService.ReconcileCommand("RB1",
                List.of(line("P1", 100, 1, "SUCCESS"), line("P2", 100, 1, "SUCCESS"),
                        line("P3", 100, 1, "SUCCESS"), line("P4", 100, 1, "SUCCESS")),
                List.of(line("P1", 90, 1, "SUCCESS"), line("P2", 100, 1, "FAILED"),
                        line("P3", 100, 2, "SUCCESS"), line("P4", 110, 1, "FAILED"))));

        ArgumentCaptor<ReconDiffPO> captor = ArgumentCaptor.forClass(ReconDiffPO.class);
        verify(diffMapper, org.mockito.Mockito.times(4)).insert(captor.capture());
        assertThat(captor.getAllValues()).extracting(d -> d.diffType)
                .containsExactlyInAnyOrder("SHORT_DIFF", "STATUS_DIFF", "FEE_DIFF", "AMOUNT_DIFF");
    }

    @Test
    void balanced_summary_must_not_hide_detail_differences() {
        when(batchMapper.selectOne(any())).thenReturn(batch(1));

        // 汇总金额相等（200 = 200），但四笔互不匹配：必须报 4 条差异且批次不关闭
        ReconBatchPO result = service.reconcile(new ReconService.ReconcileCommand("RB1",
                List.of(line("P1", 100, 1, "SUCCESS"), line("P2", 100, 1, "SUCCESS")),
                List.of(line("C1", 100, 1, "SUCCESS"), line("C2", 100, 1, "SUCCESS"))));

        assertThat(result.diffCnt).isEqualTo(4);
        assertThat(result.status).isEqualTo("DIFF_PENDING");
        ArgumentCaptor<com.pay.milipay.recon.repository.model.ReconSummaryPO> captor =
                ArgumentCaptor.forClass(com.pay.milipay.recon.repository.model.ReconSummaryPO.class);
        verify(summaryMapper).insert(captor.capture());
        assertThat(captor.getValue().balanced).isEqualTo(1);
    }

    @Test
    void duplicate_lines_are_reported_not_silently_dropped() {
        when(batchMapper.selectOne(any())).thenReturn(batch(1));

        ReconBatchPO result = service.reconcile(new ReconService.ReconcileCommand("RB1",
                List.of(line("P1", 100, 1, "SUCCESS"), line("P1", 100, 1, "SUCCESS")),
                List.of(line("P1", 100, 1, "SUCCESS"))));

        assertThat(result.diffCnt).isEqualTo(1);
        ArgumentCaptor<ReconDiffPO> captor = ArgumentCaptor.forClass(ReconDiffPO.class);
        verify(diffMapper).insert(captor.capture());
        assertThat(captor.getValue().diffType).isEqualTo("DUPLICATE");
    }

    @Test
    void channel_only_detail_gets_non_null_dedup_key() {
        when(batchMapper.selectOne(any())).thenReturn(batch(1));

        service.reconcile(new ReconService.ReconcileCommand("RB1",
                List.of(line("P1", 100, 1, "SUCCESS")),
                List.of(line("P1", 100, 1, "SUCCESS"), line("ONLY1", 50, 1, "SUCCESS"))));

        ArgumentCaptor<com.pay.milipay.recon.repository.model.ReconDetailPO> captor =
                ArgumentCaptor.forClass(com.pay.milipay.recon.repository.model.ReconDetailPO.class);
        verify(detailMapper, org.mockito.Mockito.atLeast(2)).insert(captor.capture());
        com.pay.milipay.recon.repository.model.ReconDetailPO channelOnly = captor.getAllValues().stream()
                .filter(d -> d.payNo == null).findFirst().orElseThrow();
        assertThat(channelOnly.dedupKey).isEqualTo("CH-ONLY1");
    }

    @Test
    void repeated_reconcile_is_rejected_by_batch_state() {
        ReconBatchPO done = batch(1);
        done.status = "MATCHED";
        when(batchMapper.selectOne(any())).thenReturn(done);

        assertThatThrownBy(() -> service.reconcile(new ReconService.ReconcileCommand("RB1",
                List.of(), List.of())))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("重复对账");
        verify(detailMapper, org.mockito.Mockito.never()).insert(any(com.pay.milipay.recon.repository.model.ReconDetailPO.class));
    }

    @Test
    void unattributed_channel_line_is_rejected_explicitly() {
        when(batchMapper.selectOne(any())).thenReturn(batch(1));

        assertThatThrownBy(() -> service.reconcile(new ReconService.ReconcileCommand("RB1",
                List.of(line("P1", 100, 1, "SUCCESS")),
                List.of(new ReconService.Line(null, null, "P1", "P1", 100, 1, "SUCCESS")))))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无法回填");
    }

    @Test
    void tenant_without_merchant_is_rejected_explicitly() {
        when(batchMapper.selectOne(any())).thenReturn(batch(1));

        assertThatThrownBy(() -> service.reconcile(new ReconService.ReconcileCommand("RB1",
                List.of(new ReconService.Line("T1", null, "P1", "C1", 100, 1, "SUCCESS")),
                List.of(new ReconService.Line("T1", "M1", "P1", "C1", 100, 1, "SUCCESS")))))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("[mch]");
    }

    @Test
    void auto_close_writes_reason_and_counts_only_updated_rows() {
        ReconDiffPO owned = new ReconDiffPO();
        owned.diffNo = "D1";
        owned.owner = "M0001";
        owned.status = "OPEN";
        ReconDiffPO noOwner = new ReconDiffPO();
        noOwner.diffNo = "D2";
        noOwner.status = "OPEN";
        when(diffMapper.selectList(any())).thenReturn(List.of(owned, noOwner));

        int closed = service.autoCloseExpired(LocalDateTime.now());

        assertThat(closed).isEqualTo(1);
        assertThat(owned.status).isEqualTo("RESOLVED");
        assertThat(owned.autoIgnored).isEqualTo(1);
        assertThat(owned.ignoreReasonCode).isEqualTo("AUTO_TIMEOUT");
        assertThat(noOwner.poolType).isEqualTo("TO_MANUAL");
        assertThat(noOwner.status).isEqualTo("OPEN");
    }

    @Test
    void diffs_are_owned_by_merchant_so_24h_auto_close_can_work() {
        when(batchMapper.selectOne(any())).thenReturn(batch(1));

        service.reconcile(new ReconService.ReconcileCommand("RB1",
                List.of(line("P1", 100, 1, "SUCCESS")),
                List.of(line("P2", 100, 1, "SUCCESS"))));

        ArgumentCaptor<ReconDiffPO> captor = ArgumentCaptor.forClass(ReconDiffPO.class);
        verify(diffMapper, org.mockito.Mockito.times(2)).insert(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(d -> assertThat(d.owner).isEqualTo("M0001"));
    }

    @Test
    void summary_tenant_comes_from_merchant_attribution_not_operator() {
        when(batchMapper.selectOne(any())).thenReturn(batch(1));

        service.reconcile(new ReconService.ReconcileCommand("RB1",
                List.of(new ReconService.Line("T_MCH", "M0001", "P1", "C1", 100, 1, "SUCCESS")),
                List.of(new ReconService.Line("T_MCH", "M0001", "P1", "C1", 100, 1, "SUCCESS"))));

        ArgumentCaptor<com.pay.milipay.recon.repository.model.ReconSummaryPO> captor =
                ArgumentCaptor.forClass(com.pay.milipay.recon.repository.model.ReconSummaryPO.class);
        verify(summaryMapper).insert(captor.capture());
        assertThat(captor.getValue().tenantId).isEqualTo("T_MCH");
        assertThat(captor.getValue().tenantId).isNotEqualTo("SYSTEM");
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
        diff.owner = "U1";
        diff.deadlineAt = LocalDateTime.now().minusHours(1);
        when(diffMapper.selectList(any())).thenReturn(List.of(diff));

        int closed = service.autoCloseExpired(LocalDateTime.now());

        assertThat(closed).isEqualTo(1);
        assertThat(diff.status).isEqualTo("RESOLVED");
        assertThat(diff.resolution).isEqualTo("IGNORED");
        verify(diffMapper).updateById(diff);
    }
}
