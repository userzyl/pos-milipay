package com.pay.milipay.recon.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.recon.mapper.ReconJobMapper;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** T-15 差异归属检查与 T-17 月度汇总上报：只聚合/提醒，不改差异金额。 */
class ReconMissingJobExecutorsTest {

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(value);
        return p;
    }

    @Test
    void t15_alerts_each_batch_with_missing_owner() {
        ReconJobMapper mapper = mock(ReconJobMapper.class);
        when(mapper.selectOwnerMissing(1000)).thenReturn(List.of(
                Map.of("diffNo", "D1", "batchNo", "B1", "tenantId", "T1"),
                Map.of("diffNo", "D2", "batchNo", "B2", "tenantId", "T1")));
        AlertApi alertApi = mock(AlertApi.class);
        when(alertApi.existsOpen(anyString(), anyString())).thenReturn(false);
        when(alertApi.raise(anyString(), anyString(), anyString()))
                .thenReturn(new AlertApi.Alert("AL1", "P1", "R", "O"));

        JobExecutor.Result result = new ReconOwnerCheckJobExecutor(mapper, provider(alertApi))
                .execute(0);

        verify(alertApi).raise(eq(AlertApi.LEVEL_P1), eq(ReconOwnerCheckJobExecutor.RULE), eq("B1"));
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(2);
    }

    @Test
    void t15_returns_zero_when_every_diff_has_owner() {
        ReconJobMapper mapper = mock(ReconJobMapper.class);
        when(mapper.selectOwnerMissing(1000)).thenReturn(List.of());
        JobExecutor.Result result = new ReconOwnerCheckJobExecutor(mapper, provider(null)).execute(0);
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isZero();
        assertThat(result.message()).contains("no recon diff without owner");
    }

    @Test
    void t17_upserts_monthly_summary_per_merchant() {
        ReconJobMapper mapper = mock(ReconJobMapper.class);
        when(mapper.selectMonthTenantChannels(any(), any())).thenReturn(List.of(
                Map.of("tenantId", "T1", "channelCode", "WXPAY")));
        ReconService reconService = mock(ReconService.class);
        YearMonth month = YearMonth.now().minusMonths(1);
        when(reconService.monthlySummary("T1", "WXPAY", month)).thenReturn(List.of(
                new ReconService.MonthlySummary("M1", 2, 1000L, 2, 1000L, 0L, true)));
        when(mapper.upsertMonthlySummary(anyString(), anyString(), anyString(), anyString(),
                anyInt(), anyLong(), anyInt(), anyLong(), anyLong(), anyInt())).thenReturn(1);

        JobExecutor.Result result = new ReconMonthlySummaryJobExecutor(mapper, reconService)
                .execute(0);

        verify(mapper).upsertMonthlySummary(eq("RSUM" + month.format(
                        java.time.format.DateTimeFormatter.ofPattern("yyyyMM"))),
                anyString(), eq("T1"), eq("M1"), eq(2), eq(1000L), eq(2), eq(1000L),
                eq(0L), eq(1));
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(1);
    }
}
