package com.pay.milipay.risk.service;

import com.pay.milipay.contracts.govern.AlertApi;
import com.pay.milipay.contracts.govern.JobExecutor;
import com.pay.milipay.risk.mapper.RiskJobMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** T-34：只生成巡检计划提醒，不伪造巡检结论。 */
class RiskInspectionPlanJobExecutorTest {

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> provider(T value) {
        ObjectProvider<T> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(value);
        return p;
    }

    @Test
    void raises_p3_plan_alert_for_due_merchant() {
        RiskJobMapper mapper = mock(RiskJobMapper.class);
        when(mapper.selectInspectionDue(any(), eq(500))).thenReturn(List.of(
                Map.of("tenantId", "T1", "mchNo", "M1")));
        AlertApi alertApi = mock(AlertApi.class);
        when(alertApi.existsOpen(anyString(), anyString())).thenReturn(false);
        when(alertApi.raise(anyString(), anyString(), anyString()))
                .thenReturn(new AlertApi.Alert("AL1", "P3", "R", "O"));

        JobExecutor.Result result = new RiskInspectionPlanJobExecutor(mapper, provider(alertApi))
                .execute(0);

        verify(alertApi).raise(eq("P3"), eq(RiskInspectionPlanJobExecutor.RULE), eq("T1:M1"));
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isEqualTo(1);
        assertThat(result.message()).contains("no inspection result fabricated");
    }

    @Test
    void returns_zero_when_no_merchant_due() {
        RiskJobMapper mapper = mock(RiskJobMapper.class);
        when(mapper.selectInspectionDue(any(), eq(500))).thenReturn(List.of());
        JobExecutor.Result result = new RiskInspectionPlanJobExecutor(mapper, provider(null))
                .execute(0);
        assertThat(result.success()).isTrue();
        assertThat(result.total()).isZero();
    }
}
