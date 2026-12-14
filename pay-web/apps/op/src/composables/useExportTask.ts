import {
  useExportTask as createExportTask,
  type ExportTaskApi,
  type ExportTaskRow as AccessExportTaskRow
} from '@pos-web/access'
import {
  downloadExportTask,
  fetchExportTaskDetail,
  findExportEndpointByPath,
  saveBlob,
  submitExportTask,
  type ExportTaskRow
} from '@/api/export-center'

/**
 * 导出任务链：提交 → 轮询 → 下载。
 *
 * access 层的状态机保持不动，本文件只把传输层换成 export-center 的 10 域端点映射：
 * ExportButton 传进来的 path 先反查到 code，再按域 DTO / @RequestParam 构造请求，
 * 不再往 `/v1/admin/export/${export_type}` 这个不存在的路径发请求。
 */
function toAccessRow(row: ExportTaskRow): AccessExportTaskRow {
  return {
    export_no: row.export_no,
    export_type: row.export_type,
    row_cnt: row.row_count,
    status: row.status,
    created_at: row.created_at || null,
    finished_at: null,
    fail_reason: null
  }
}

export function useExportTask() {
  const api: ExportTaskApi = {
    submit(path, query, idempotencyKey) {
      const spec = findExportEndpointByPath(path)
      if (!spec) {
        return Promise.reject(new Error(`导出端点未登记：${path}`))
      }
      return submitExportTask(
        { export_type: spec.code, filters: query },
        idempotencyKey
      ).then(toAccessRow)
    },
    fetch(exportNo) {
      return fetchExportTaskDetail(exportNo).then(toAccessRow)
    },
    download: downloadExportTask,
    save: saveBlob
  }
  return createExportTask(api)
}
