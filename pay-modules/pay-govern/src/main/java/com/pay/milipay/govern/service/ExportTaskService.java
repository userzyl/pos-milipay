package com.pay.milipay.govern.service;

import com.pay.milipay.govern.repository.model.ExportTaskPO;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public interface ExportTaskService {

    /** 导出提交：新增 purpose（用途必填，§15.6.1）；rowCountHint 用于 5000 行同步阈值判定。 */
    public record ExportSubmission(String exportType, String tenantId, String filterJson,
                                   String operator, String purpose, Long rowCountHint,
                                   Supplier<List<Map<String, Object>>> data) {

        /** 兼容旧调用：无用途、无行数提示（一律走异步）。 */
        public ExportSubmission(String exportType, String tenantId, String filterJson,
                                String operator, Supplier<List<Map<String, Object>>> data) {
            this(exportType, tenantId, filterJson, operator, null, null, data);
        }
    }

    /** 同步下载阈值（§3.12.3）：≤5000 行同步，超出走异步。 */
    int SYNC_ROW_THRESHOLD = 5000;

    /** 下载链接有效期天数（§3.12.3）。 */
    int LINK_VALID_DAYS = 7;

    public ExportTaskPO submit(ExportSubmission submission);
    public void run(String exportNo, Supplier<List<Map<String, Object>>> data);
    public ExportTaskPO find(String exportNo);

    /**
     * 同步导出（≤5000 行）：直接返回文件，不落后台线程。
     *
     * @return 已完成（DONE）的任务
     */
    default ExportTaskPO submitSync(ExportSubmission submission) {
        ExportTaskPO task = submit(submission);
        run(task.exportNo, submission.data());
        return find(task.exportNo);
    }

    /** 租户侧读取任务：非本租户一律同形 404。 */
    default ExportTaskPO findForTenant(String exportNo, String tenantId) {
        ExportTaskPO po = find(exportNo);
        if (tenantId == null || !tenantId.equals(po.tenantId)) {
            throw new com.pay.milipay.common.error.BizException(
                    com.pay.milipay.common.error.CommonErrorCode.RESOURCE_NOT_FOUND);
        }
        return po;
    }

    default java.nio.file.Path requireFileForTenant(String exportNo, String tenantId) {
        findForTenant(exportNo, tenantId);
        return requireFile(exportNo);
    }
    public Path requireFile(String exportNo);
    public String fileName(String exportNo);
    public void shutdown();
}
