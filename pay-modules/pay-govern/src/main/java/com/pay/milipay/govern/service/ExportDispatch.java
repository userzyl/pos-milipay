package com.pay.milipay.govern.service;

import com.pay.milipay.govern.repository.model.ExportTaskPO;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/**
 * 导出发送分流（§3.12.3：{@code ≤5000} 行同步，超出走异步）。
 *
 * <p><b>为什么用探测而不是请求参数</b>：行数是服务端才知道的事实，
 * 让前端传一个"大概多少行"既不可信也会污染 API 契约。
 * 这里用 {@code ExportDataApi.rows(kind, filters, limit)} 的 limit 能力，
 * 先取 {@code SYNC_ROW_THRESHOLD + 1} 行做探测——取到 5001 行即超阈值，
 * 只取前 5001 行不会拖垮内存；≤5000 行时这些行正好就是全部结果，可直接复用不再查第二遍。</p>
 *
 * <p><b>为什么探测失败要走异步</b>：探测抛异常时无法判断规模，
 * 同步执行会占用请求线程直到数据写完。缺省保守走异步，代价只是多一次轮询。</p>
 *
 * <p>本类存在之前，{@code ExportTaskService.submitSync()} 是无调用方、无测试覆盖的死代码，
 * 导致 {@code SYNC_ROW_THRESHOLD = 5000} 这条契约一直没生效。</p>
 */
public final class ExportDispatch {

    private ExportDispatch() {
    }

    /**
     * 已知行数时分流。
     *
     * @param service    导出服务
     * @param submission 提交内容；{@code rowCountHint} 为 null 时走异步
     * @return 任务；同步时状态已为 DONE
     */
    public static ExportTaskPO dispatch(ExportTaskService service,
                                        ExportTaskService.ExportSubmission submission) {
        Long hint = submission.rowCountHint();
        if (hint != null && hint > 0 && hint <= ExportTaskService.SYNC_ROW_THRESHOLD) {
            return service.submitSync(submission);
        }
        return service.submit(submission);
    }

    /**
     * 探测行数后分流：先取 {@code 阈值+1} 行，够小就同步返回这一批，否则异步重跑。
     *
     * <p>{@code probe} 必须是"带 limit 的加载函数"本身，不能是已物化好的 List——
     * 否则大结果集已经进内存，再判断同步异步没有意义。</p>
     *
     * @param probe 带 limit 的加载函数（如 {@code limit -> provider.rows(kind, filters, limit)}）
     */
    public static ExportTaskPO dispatchProbed(ExportTaskService service, String exportType,
                                              String tenantId, String filterJson, String operator,
                                              String purpose,
                                              IntFunction<List<Map<String, Object>>> probe) {
        int threshold = ExportTaskService.SYNC_ROW_THRESHOLD;
        List<Map<String, Object>> probeRows;
        try {
            probeRows = probe.apply(threshold + 1);
        } catch (RuntimeException e) {
            probeRows = null;
        }
        if (probeRows != null && probeRows.size() <= threshold) {
            List<Map<String, Object>> rows = List.copyOf(probeRows);
            Supplier<List<Map<String, Object>>> data = () -> rows;
            return service.submitSync(new ExportTaskService.ExportSubmission(
                    exportType, tenantId, filterJson, operator, purpose,
                    (long) rows.size(), data));
        }
        return service.submit(new ExportTaskService.ExportSubmission(
                exportType, tenantId, filterJson, operator, purpose, null,
                () -> probe.apply(Integer.MAX_VALUE)));
    }
}
