import type { ExportTaskRow } from '@pos-web/access'
import { http } from './instance'

/** 商户端导出任务：提交在 /v1/mch/{资源}/export，任务链固定在 /v1/mch/export。 */
export type { ExportTaskRow }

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
  return http.get<ExportTaskRow>(`/v1/mch/export/${encodeURIComponent(exportNo)}`)
}

export function downloadExport(exportNo: string): Promise<Blob> {
  return http.download(`/v1/mch/export/${encodeURIComponent(exportNo)}/download`)
}
