package com.pay.milipay.govern.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pay.milipay.govern.repository.model.ExportTaskPO;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * §3.12.3 B-21：导出 5000 行同步阈值分流。
 *
 * <p>背景：{@code SYNC_ROW_THRESHOLD = 5000} 声明后长期无引用，
 * {@code submitSync()} 是无调用方、无测试覆盖的死代码，导致这条契约从未生效。</p>
 */
class ExportDispatchTest {

    private final ExportTaskService service = mock(ExportTaskService.class);

    private static ExportTaskPO task(String status) {
        ExportTaskPO po = new ExportTaskPO();
        po.exportNo = "EX1";
        po.status = status;
        return po;
    }

    private static List<Map<String, Object>> rows(int count) {
        List<Map<String, Object>> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            list.add(Map.of("i", i));
        }
        return list;
    }

    @Test
    void smallResultGoesSync() {
        when(service.submitSync(any())).thenReturn(task("DONE"));

        ExportTaskPO result = ExportDispatch.dispatchProbed(service, "TRADE", "T1", "{}", "u1",
                null, limit -> rows(10));

        assertThat(result.status).isEqualTo("DONE");
        // 探测拿到全部结果后同步执行，不再走异步
        verify(service).submitSync(any());
        verify(service, never()).submit(any());
    }

    @Test
    void largeResultGoesAsync() {
        when(service.submit(any())).thenReturn(task("PENDING"));

        ExportTaskPO result = ExportDispatch.dispatchProbed(service, "TRADE", "T1", "{}", "u1",
                null, limit -> rows(limit > 5000 ? 5001 : limit));

        assertThat(result.status).isEqualTo("PENDING");
        verify(service).submit(any());
        verify(service, never()).submitSync(any());
    }

    @Test
    void probeUsesThresholdPlusOne() {
        // 探测必须以 5001 为上限：取 5000 行无法区分"正好 5000"与"超过 5000"
        int[] observed = new int[1];
        when(service.submit(any())).thenReturn(task("PENDING"));

        ExportDispatch.dispatchProbed(service, "TRADE", "T1", "{}", "u1", null, limit -> {
            observed[0] = limit;
            return rows(limit);
        });

        assertThat(observed[0]).isEqualTo(ExportTaskService.SYNC_ROW_THRESHOLD + 1);
    }

    @Test
    void exactlyThresholdRowsGoesSync() {
        // 边界：正好 5000 行走同步（文档是"≤5000 同步"）
        when(service.submitSync(any())).thenReturn(task("DONE"));

        ExportTaskPO result = ExportDispatch.dispatchProbed(service, "TRADE", "T1", "{}", "u1",
                null, limit -> rows(Math.min(limit, ExportTaskService.SYNC_ROW_THRESHOLD)));

        assertThat(result.status).isEqualTo("DONE");
        verify(service).submitSync(any());
    }

    @Test
    void probeFailureFallsBackToAsync() {
        // 探测抛异常时无法判断规模 → 保守走异步，不能占用请求线程
        when(service.submit(any())).thenReturn(task("PENDING"));

        ExportTaskPO result = ExportDispatch.dispatchProbed(service, "TRADE", "T1", "{}", "u1",
                null, limit -> {
                    if (limit <= 5001) {
                        throw new IllegalStateException("probe failed");
                    }
                    return rows(10);
                });

        assertThat(result.status).isEqualTo("PENDING");
        verify(service).submit(any());
        verify(service, never()).submitSync(any());
    }

    @Test
    void knownHintBelowThresholdGoesSync() {
        when(service.submitSync(any())).thenReturn(task("DONE"));
        ExportTaskService.ExportSubmission submission = new ExportTaskService.ExportSubmission(
                "TRADE", "T1", "{}", "u1", "audit", 100L, () -> rows(100));

        ExportDispatch.dispatch(service, submission);

        verify(service).submitSync(any());
    }

    @Test
    void knownHintAboveThresholdGoesAsync() {
        when(service.submit(any())).thenReturn(task("PENDING"));
        ExportTaskService.ExportSubmission submission = new ExportTaskService.ExportSubmission(
                "TRADE", "T1", "{}", "u1", "audit", 20000L, () -> rows(1));

        ExportDispatch.dispatch(service, submission);

        verify(service).submit(any());
        verify(service, never()).submitSync(any());
    }

    @Test
    void nullHintGoesAsync() {
        // 不知道规模时保守走异步：同步执行等于把"会不会 OOM"交给运气
        when(service.submit(any())).thenReturn(task("PENDING"));
        ExportTaskService.ExportSubmission submission = new ExportTaskService.ExportSubmission(
                "TRADE", "T1", "{}", "u1", () -> rows(1));

        ExportDispatch.dispatch(service, submission);

        verify(service).submit(any());
    }
}
