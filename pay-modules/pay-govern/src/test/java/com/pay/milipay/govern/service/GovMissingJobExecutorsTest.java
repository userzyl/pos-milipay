package com.pay.milipay.govern.service;

import com.pay.milipay.common.error.BizException;
import com.pay.milipay.common.error.CommonErrorCode;
import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.govern.mapper.OpsQueryMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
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

/** T-28～T-30、T-33、T-35～T-38：治理域新增执行器的真实判定与闸门。 */
class GovMissingJobExecutorsTest {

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

    @Test
    void t28_alerts_failed_jobs_and_reports_open_alerts() {
        OpsQueryMapper mapper = mock(OpsQueryMapper.class);
        when(mapper.selectJobFailures(any())).thenReturn(List.of(Map.of("jobCode", "T-01", "failCount", 2)));
        when(mapper.countOpenAlerts()).thenReturn(3L);
        AlertApi alertApi = alertApi();

        JobExecutor.Result result = new MetricsPatrolJobExecutor(mapper, provider(alertApi)).execute(0);

        verify(alertApi).raise(eq(AlertApi.LEVEL_P2), eq(MetricsPatrolJobExecutor.RULE), eq("T-01"));
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.message()).contains("openAlerts=3");
    }

    @Test
    void t29_raises_p0_on_consecutive_financial_failure() {
        OpsQueryMapper mapper = mock(OpsQueryMapper.class);
        when(mapper.selectRecentJobStatuses(anyString(), eq(2))).thenReturn(List.of());
        when(mapper.selectRecentJobStatuses("T-01", 2)).thenReturn(List.of("FAILED", "FAILED"));
        AlertApi alertApi = alertApi();

        JobExecutor.Result result = new JobThresholdJudgeJobExecutor(mapper, provider(alertApi))
                .execute(0);

        verify(alertApi).raise(eq("P0"), eq(JobThresholdJudgeJobExecutor.RULE), eq("T-01"));
        assertThat(result.total()).isEqualTo(1);
    }

    @Test
    void t30_escalates_overdue_unacked_alerts() {
        OpsQueryMapper mapper = mock(OpsQueryMapper.class);
        when(mapper.selectUnackedAlerts(eq("P0"), any(), eq(200)))
                .thenReturn(List.of(Map.of("alertNo", "AL9")));
        when(mapper.selectUnackedAlerts(eq("P1"), any(), eq(200))).thenReturn(List.of());
        AlertApi alertApi = alertApi();

        JobExecutor.Result result = new AlertEscalationJobExecutor(mapper, provider(alertApi))
                .execute(0);

        verify(alertApi).raise(eq("P0"), eq(AlertEscalationJobExecutor.RULE), eq("AL9"));
        assertThat(result.total()).isEqualTo(1);
    }

    @Test
    void t33_degrades_arrears_tenant_but_blocks_l4_for_manual_confirm() {
        OpsQueryMapper mapper = mock(OpsQueryMapper.class);
        when(mapper.selectArrearsTenants()).thenReturn(List.of(
                Map.of("tenantId", "T1", "status", "ARREARS",
                        "arrearsSince", LocalDateTime.now().minusDays(10))));
        TenantLifecycleService lifecycle = mock(TenantLifecycleService.class);
        when(lifecycle.applyDegrade("T1", 10, false, "T-33"))
                .thenThrow(new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "升 L4 必须人工确认（§14.2 第 3114 行）"));
        AlertApi alertApi = alertApi();

        JobExecutor.Result result = new TenantArrearsPatrolJobExecutor(mapper, lifecycle,
                provider(alertApi)).execute(0);

        verify(alertApi).raise(eq(AlertApi.LEVEL_P1), eq(TenantArrearsPatrolJobExecutor.RULE), eq("T1"));
        assertThat(result.success()).isTrue();
        assertThat(result.message()).contains("l4ManualBlocked=1");
    }

    @Test
    void t35_day_cut_is_idempotent_and_single_instance() {
        OpsQueryMapper mapper = mock(OpsQueryMapper.class);
        String target = LocalDate.now().minusDays(1).format(DateTimeFormatter.BASIC_ISO_DATE);
        when(mapper.selectConfigValue("ENV", "", DayCutJobExecutor.KEY)).thenReturn(target);
        ConfigService config = mock(ConfigService.class);

        JobExecutor.Result result = new DayCutJobExecutor(mapper, config).execute(0);
        JobExecutor.Result shard = new DayCutJobExecutor(mapper, config).execute(2);

        verify(config, never()).publish(any());
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isZero();
        assertThat(shard.message()).contains("shard 2 skipped");
    }

    @Test
    void t36_archives_closed_tenant_only_after_guard() {
        OpsQueryMapper mapper = mock(OpsQueryMapper.class);
        when(mapper.selectTenantsArchiveDue(any(), eq(200)))
                .thenReturn(List.of(Map.of("tenantId", "T1")));
        DataLifecycleGuardService guard = mock(DataLifecycleGuardService.class);
        DataLifecycleActionService action = mock(DataLifecycleActionService.class);
        when(action.archive("T1")).thenReturn(3);

        JobExecutor.Result result = new ArchiveJobExecutor(mapper, guard, action).execute(0);

        verify(guard).assertArchiveAllowed("T1");
        verify(action).archive("T1");
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.message()).contains("rows=3");
    }

    @Test
    void t37_fails_when_rearchive_row_count_shrinks() {
        OpsQueryMapper mapper = mock(OpsQueryMapper.class);
        when(mapper.selectArchiveGapTenants(any(), any(), eq(200)))
                .thenReturn(List.of(Map.of("tenantId", "T1", "lastRowCnt", 10L)));
        DataLifecycleGuardService guard = mock(DataLifecycleGuardService.class);
        DataLifecycleActionService action = mock(DataLifecycleActionService.class);
        when(action.archive("T1")).thenReturn(3);
        AlertApi alertApi = alertApi();

        JobExecutor.Result result = new ReArchiveJobExecutor(mapper, guard, action,
                provider(alertApi)).execute(0);

        verify(alertApi).raise(eq(AlertApi.LEVEL_P1), eq(ReArchiveJobExecutor.RULE), eq("T1"));
        assertThat(result.success()).isFalse();
        assertThat(result.fail()).isEqualTo(1);
    }

    @Test
    void t38_cleanup_skips_legal_hold_and_never_bypasses() {
        OpsQueryMapper mapper = mock(OpsQueryMapper.class);
        when(mapper.selectLifecycleTenants(500)).thenReturn(List.of("T1", "T2"));
        DataLifecycleGuardService guard = mock(DataLifecycleGuardService.class);
        org.mockito.Mockito.doThrow(new BizException(CommonErrorCode.ILLEGAL_STATE_TRANSITION,
                        "司法保全中，禁止清理")).when(guard).assertCleanupAllowed("T1");
        DataLifecycleActionService action = mock(DataLifecycleActionService.class);
        when(action.cleanup("T2")).thenReturn(4);

        JobExecutor.Result result = new DataCleanupJobExecutor(mapper, guard, action).execute(0);

        verify(action, never()).cleanup("T1");
        verify(action).cleanup("T2");
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(4);
        assertThat(result.message()).contains("skipped=1");
    }
}
