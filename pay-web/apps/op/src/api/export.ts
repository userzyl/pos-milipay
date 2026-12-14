import type { ExportTaskRow } from '@pos-web/access'
import { http } from './instance'

/** 导出任务（26 §export_task）：提交只拿任务号，文件生成完再下载。 */
export type { ExportTaskRow }

/** 查询参数拼进 URL：导出提交接口只收 query，不收 body。 */
function withQuery(path: string, query?: Readonly<Record<string, string | undefined>>): string {
  if (!query) return path
  const search = new URLSearchParams()
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== '') search.set(key, value)
  }
  const suffix = search.toString()
  return suffix ? `${path}?${suffix}` : path
}

export function submitExport(
  path: string,
  query: Readonly<Record<string, string | undefined>> | undefined,
  idempotencyKey: string
): Promise<ExportTaskRow> {
  return http.post<ExportTaskRow>(withQuery(path, query), undefined, { idempotencyKey })
}

export function fetchExportTask(exportNo: string): Promise<ExportTaskRow> {
  return http.get<ExportTaskRow>(`/v1/admin/export/${encodeURIComponent(exportNo)}`)
}

export function downloadExport(exportNo: string): Promise<Blob> {
  return http.download(`/v1/admin/export/${encodeURIComponent(exportNo)}/download`)
}

/** 浏览器落盘；文件名用 export_no，不用服务端未校验字段拼路径。 */
export function saveBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = filename
  anchor.rel = 'noopener'
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  window.setTimeout(() => URL.revokeObjectURL(url), 0)
}
