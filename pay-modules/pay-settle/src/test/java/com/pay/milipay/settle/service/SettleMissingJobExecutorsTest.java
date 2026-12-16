package com.pay.milipay.settle.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.settle.mapper.SettleDerivationMapper;
import com.pay.milipay.settle.mapper.SettleJobMapper;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** T-01～T-07、T-09、T-10：新增资金类执行器的真实计数与失败隔离。 */
class SettleMissingJobExecutorsTest {

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(value);
        return p;
    }

    private static AlertApi alertApi() {
        AlertApi api = mock(AlertApi.class);
        when(api.existsOpen(anyString(), anyString())).thenReturn(false);
        when(api.raise(anyString(), anyString(), anyString()))
                .thenReturn(new AlertApi.Alert("AL1", "P1", "R", "O"));
        return api;
    }

    private static Map<String, Object> row(String k1, Object v1, String k2, Object v2) {
        return Map.of(k1, v1, k2, v2);
    }

    @Test
    void t01_generates_settle_for_each_scope_and_isolates_failure() {
        SettleJobMapper mapper = mock(SettleJobMapper.class);
        when(mapper.selectSettleScopes(any(), any())).thenReturn(List.of(
                row("tenantId", "T1", "mchNo", "M1"),
                row("tenantId", "T2", "mchNo", "M2")));
        SettleService settleService = mock(SettleService.class);
        when(settleService.deriveAndCalculateByTiming(eq("T2"), anyString(), anyString(),
                eq("M2"), any(), any(), any()))
                .thenThrow(new IllegalStateException("recon not ready"));

        JobExecutor.Result result = new SettleGenerateJobExecutor(mapper, settleService).execute(0);

        verify(settleService).deriveAndCalculateByTiming(eq("T1"), anyString(), anyString(),
                eq("M1"), any(), any(), any());
        assertThat(result.success()).isFalse();
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.fail()).isEqualTo(1);
        assertThat(result.message()).contains("failed=1");
    }

    @Test
    void t01_returns_zero_when_no_billable_scope() {
        SettleJobMapper mapper = mock(SettleJobMapper.class);
        when(mapper.selectSettleScopes(any(), any())).thenReturn(List.of());
        JobExecutor.Result result = new SettleGenerateJobExecutor(mapper, mock(SettleService.class))
                .execute(0);
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isZero();
        assertThat(result.message()).contains("no billable scopes");
    }

    @Test
    void t02_reminds_but_never_confirms() {
        SettleJobMapper mapper = mock(SettleJobMapper.class);
        when(mapper.selectReviewDueSettles(any(), eq(200)))
                .thenReturn(List.of(row("settleNo", "SO1", "tenantId", "T1")));
        AlertApi alertApi = alertApi();
        SettleService settleService = mock(SettleService.class);

        JobExecutor.Result result = new SettleReviewReminderJobExecutor(mapper, provider(alertApi))
                .execute(0);

        verify(alertApi).raise(eq(AlertApi.LEVEL_P1), eq(SettleReviewReminderJobExecutor.RULE), eq("SO1"));
        verify(settleService, never()).confirm(any(), any(), any());
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(1);
    }

    @Test
    void t03_retries_split_with_isolation() {
        SettleJobMapper mapper = mock(SettleJobMapper.class);
        when(mapper.selectSplitRetryable(any(), eq(200))).thenReturn(List.of(
                row("tenantId", "T1", "splitNo", "SP1"),
                row("tenantId", "T1", "splitNo", "SP2")));
        SplitService splitService = mock(SplitService.class);
        when(splitService.retry("T1", "SP2")).thenThrow(new IllegalStateException("channel down"));

        JobExecutor.Result result = new SplitRetryJobExecutor(mapper, splitService).execute(0);

        verify(splitService).retry("T1", "SP1");
        assertThat(result.success()).isFalse();
        assertThat(result.fail()).isEqualTo(1);
    }

    @Test
    void t04_alerts_p0_when_derived_amount_differs() {
        SettleJobMapper mapper = mock(SettleJobMapper.class);
        when(mapper.selectSettleOrdersForCheck(anyString(), eq(500))).thenReturn(List.of(Map.of(
                "settleNo", "SO1", "tenantId", "T1", "mchNo", "M1",
                "gross", 1000L, "fee", 10L, "refundAmt", 0L, "splitAmount", 0L,
                "penaltyAndArrears", 0L, "net", 990L)));
        SettleDerivationService derivation = mock(SettleDerivationService.class);
        when(derivation.derive("T1", "M1", LocalDate.now().minusDays(1)
                .format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)))
                .thenReturn(new SettleDerivationService.Derived(1000L, 20L, 0L, 0L, 0L));
        AlertApi alertApi = alertApi();

        JobExecutor.Result result = new SettleResultCheckJobExecutor(mapper, derivation, provider(alertApi))
                .execute(0);

        verify(alertApi).raise(eq("P0"), eq(SettleResultCheckJobExecutor.RULE), eq("SO1"));
        assertThat(result.success()).isFalse();
        assertThat(result.fail()).isEqualTo(1);
    }

    @Test
    void t05_reminds_without_auto_payout() {
        SettleJobMapper mapper = mock(SettleJobMapper.class);
        when(mapper.selectPayoutPending(any(), eq(200)))
                .thenReturn(List.of(row("payoutNo", "PO1", "tenantId", "T1")));
        when(mapper.selectSettleConfirmedWithoutPayout(200)).thenReturn(List.of());
        AlertApi alertApi = alertApi();

        JobExecutor.Result result = new PayoutPendingReminderJobExecutor(mapper, provider(alertApi))
                .execute(0);

        verify(alertApi).raise(eq(AlertApi.LEVEL_P1), eq(PayoutPendingReminderJobExecutor.RULE_PAYOUT), eq("PO1"));
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(1);
    }

    @Test
    void t06_creates_bill_but_never_marks_paid() {
        SettleJobMapper mapper = mock(SettleJobMapper.class);
        when(mapper.selectProfitConfirmedWithoutBill(200)).thenReturn(List.of(
                row("tenantId", "T1", "profitNo", "PR1")));
        when(mapper.selectProfitBillPending(any(), eq(200))).thenReturn(List.of());
        ProfitService profitService = mock(ProfitService.class);

        JobExecutor.Result result = new ProfitPayoutJobExecutor(mapper, profitService, provider(alertApi()))
                .execute(0);

        verify(profitService).createBill("T1", "PR1", "BANK");
        verify(profitService, never()).markPaid(any(), any(), any());
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(1);
    }

    @Test
    void t07_raises_p0_per_unbalanced_account() {
        SettleJobMapper mapper = mock(SettleJobMapper.class);
        when(mapper.selectUnbalancedAccounts(500)).thenReturn(List.of(Map.of(
                "accountNo", "A1", "tenantId", "T1", "balance", 10L,
                "available", 8L, "frozen", 1L, "inTransit", 0L)));
        AlertApi alertApi = alertApi();

        JobExecutor.Result result = new AccountBalancePatrolJobExecutor(mapper, provider(alertApi))
                .execute(0);

        verify(alertApi).raise(eq("P0"), eq(AccountBalancePatrolJobExecutor.RULE), eq("A1"));
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(1);
    }

    @Test
    void t09_reports_outstanding_tail_diff() {
        SettleDerivationMapper derivation = mock(SettleDerivationMapper.class);
        when(derivation.selectTailDiffTenants())
                .thenReturn(List.of(row("tenantId", "T1", "parkedBalance", -5L)));
        AlertApi alertApi = alertApi();

        JobExecutor.Result result = new TailDiffSummaryJobExecutor(derivation, provider(alertApi))
                .execute(0);

        verify(alertApi).raise(eq(AlertApi.LEVEL_P2), eq(TailDiffSummaryJobExecutor.RULE),
                anyString());
        assertThat(result.total()).isEqualTo(1);
    }

    @Test
    void t10_alerts_guarantee_flow_mismatch() {
        SettleJobMapper mapper = mock(SettleJobMapper.class);
        when(mapper.selectGuaranteeFlowMismatch(500)).thenReturn(List.of(Map.of(
                "tenantId", "T1", "spNo", "SP1", "derivedBalance", 100L, "lastBalance", 90L)));
        AlertApi alertApi = alertApi();

        JobExecutor.Result result = new GuaranteeFlowCheckJobExecutor(mapper, provider(alertApi))
                .execute(0);

        verify(alertApi).raise(eq(AlertApi.LEVEL_P1), eq(GuaranteeFlowCheckJobExecutor.RULE), eq("T1:SP1"));
        assertThat(result.total()).isEqualTo(1);
    }
}
