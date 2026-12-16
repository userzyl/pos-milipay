package com.pay.milipay.govern.service;

import com.pay.milipay.govern.*;
import com.pay.milipay.govern.service.*;
import com.pay.milipay.govern.repository.*;
import com.pay.milipay.govern.repository.model.*;

import com.pay.milipay.govern.service.impl.DataLifecycleActionServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pay.milipay.common.error.BizException;
import com.pay.milipay.govern.repository.LifecycleBusinessRepository;
import com.pay.milipay.govern.repository.LifecycleScopeRepository;
import com.pay.milipay.govern.service.DataLifecycleActionService;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** P1-13 / 19 §9.1：归档覆盖业务数据；销毁四步与审批/证明。 */
class DataLifecycleActionServiceTest {

    @TempDir
    Path tempDir;

    private final LifecycleBusinessRepository business = mock(LifecycleBusinessRepository.class);
    private final LifecycleScopeRepository scope = mock(LifecycleScopeRepository.class);
    private final DataLifecycleGuardService guard = mock(DataLifecycleGuardService.class);
    private final LogQueryService logQueryService = mock(LogQueryService.class);

    private DataLifecycleActionService service() {
        when(business.selectPayOrders("T1")).thenReturn(List.of(Map.of("pay_no", "P1", "amount", 100)));
        when(business.selectRefundOrders("T1")).thenReturn(List.of(Map.of("refund_no", "R1")));
        when(business.selectSettleOrders("T1")).thenReturn(List.of(Map.of("settle_no", "S1")));
        when(business.selectPayTraces("T1")).thenReturn(List.of());
        when(business.selectRefundTraces("T1")).thenReturn(List.of());
        when(business.selectAccountFlows("T1")).thenReturn(List.of());
        when(business.selectVouchers("T1")).thenReturn(List.of());
        when(business.selectEntries("T1")).thenReturn(List.of());
        when(business.selectReconDetails("T1")).thenReturn(List.of());
        when(business.selectReconDiffs("T1")).thenReturn(List.of());
        when(business.selectReconSummaries("T1")).thenReturn(List.of());
        when(business.selectPriceTaxChecks("T1")).thenReturn(List.of());
        when(business.selectPayouts("T1")).thenReturn(List.of(Map.of("payout_no", "PO1")));
        when(business.selectSplitOrders("T1")).thenReturn(List.of(Map.of("split_no", "SP1")));
        when(business.selectProfitOrders("T1")).thenReturn(List.of(Map.of("profit_no", "PR1")));
        when(business.selectGuaranteeFlows("T1")).thenReturn(List.of(Map.of("flow_no", "GF1")));
        when(business.selectAdjustOrders("T1")).thenReturn(List.of(Map.of("adjust_no", "AD1")));
        when(business.selectOutbox("T1")).thenReturn(List.of(Map.of("message_no", "M1")));
        when(business.selectAttributionSnapshots("T1")).thenReturn(List.of(Map.of("pay_no", "P1")));
        when(business.selectAbnormalOrders("T1")).thenReturn(List.of(Map.of("pay_no", "P1")));
        when(business.selectDisputeCases("T1")).thenReturn(List.of(Map.of("case_no", "D1")));
        when(business.selectChargebackCases("T1")).thenReturn(List.of(Map.of("case_no", "C1")));
        org.springframework.transaction.support.TransactionTemplate template =
                mock(org.springframework.transaction.support.TransactionTemplate.class);
        org.mockito.Mockito.doAnswer(inv -> {
            java.util.function.Consumer<org.springframework.transaction.TransactionStatus> c =
                    inv.getArgument(0);
            c.accept(null);
            return null;
        }).when(template).executeWithoutResult(org.mockito.ArgumentMatchers.any());
        org.mockito.Mockito.when(template.execute(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(inv -> {
                    org.springframework.transaction.support.TransactionCallback<?> cb =
                            inv.getArgument(0);
                    return cb.doInTransaction(null);
                });
        return new DataLifecycleActionServiceImpl(business, scope, guard, new ObjectMapper(),
                logQueryService, tempDir.toString(), template);
    }

    @Test
    void archive_exports_pay_refund_and_settle_data() throws Exception {
        int rows = service().archive("T1");

        assertThat(rows).isEqualTo(13);
        verify(business).insertExportTask(any(), eq("T1"), eq(13), any());
        verify(logQueryService).appendOpLog(eq("T1"), any(), eq("LIFECYCLE"), eq("ARCHIVE"),
                any(), any(), any(), any());
        verify(business).selectOutbox("T1");
        verify(business).selectAttributionSnapshots("T1");
        verify(business).selectAbnormalOrders("T1");
        verify(business).selectDisputeCases("T1");
        verify(business).selectChargebackCases("T1");
        try (var files = Files.list(tempDir)) {
            java.nio.file.Path file = files.findFirst().orElseThrow();
            String json = Files.readString(file);
            assertThat(json).contains("\"payouts\"", "PO1", "\"splitOrders\"",
                    "\"profitOrders\"", "\"guaranteeFlows\"", "\"adjustOrders\"",
                    "\"outboxMessages\"", "\"attributionSnapshots\"",
                    "\"abnormalOrders\"", "\"disputeCases\"", "\"chargebackCases\"");
        }
    }

    @Test
    void destroy_without_approval_is_rejected_and_deletes_nothing() {
        when(business.findDestroyApproval("T1")).thenReturn(null);

        assertThatThrownBy(() -> service().destroy("T1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批");
    }

    @Test
    void destroy_is_blocked_by_service_level_guard() {
        org.mockito.Mockito.doThrow(new BizException(
                        com.pay.milipay.common.error.CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "司法保全中，禁止DESTROY"))
                .when(guard).assertDestroyAllowed("T1");

        assertThatThrownBy(() -> service().destroy("T1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("司法保全");
        verify(business, never()).findDestroyApproval(any());
    }

    @Test
    void approval_advance_failure_aborts_and_keeps_export() throws Exception {
        when(business.findDestroyApproval("T1")).thenReturn("AP001");
        when(business.markApprovalExecuted("AP001")).thenReturn(0);
        DataLifecycleActionService svc = service();

        assertThatThrownBy(() -> svc.destroy("T1"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("审批状态推进失败");
        try (var files = Files.list(tempDir)) {
            assertThat(files.count()).isEqualTo(1);
        }
    }

    @Test
    void proof_failure_keeps_export_and_does_not_advance_approval() throws Exception {
        when(business.findDestroyApproval("T1")).thenReturn("AP001");
        org.mockito.Mockito.doThrow(new IllegalStateException("destroy_record write failed"))
                .when(scope).insertDestroyRecordWithProof(any(), any(), anyInt(), any(), any());
        DataLifecycleActionService svc = service();

        assertThatThrownBy(() -> svc.destroy("T1"))
                .isInstanceOf(RuntimeException.class);
        verify(business, never()).markApprovalExecuted(any());
        try (var files = Files.list(tempDir)) {
            assertThat(files.count()).isEqualTo(1); // 导出文件保留，可重试/人工核验
        }
    }

    @Test
    void destroy_with_approval_archives_and_only_cleans_runtime_outbox() throws Exception {
        when(business.findDestroyApproval("T1")).thenReturn("AP001");
        when(business.deleteOutbox("T1")).thenReturn(2);
        when(business.markApprovalExecuted("AP001")).thenReturn(1);
        DataLifecycleActionService svc = service();

        int deleted = svc.destroy("T1");

        // OPS-03 拍板 A：交易/资金/对账主表只归档不删除，销毁只清理运行时 outbox。
        assertThat(deleted).isEqualTo(2);
        verify(business).insertExportTask(any(), eq("T1"), eq(13), any());
        verify(scope).insertDestroyRecordWithProof(any(), any(), eq(2), eq("AP001"), any());
        verify(business).deleteOutbox("T1");
        try (var files = Files.list(tempDir)) {
            assertThat(files.count()).isZero();
        }
    }
}
