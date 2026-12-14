import { computed, onScopeDispose, ref } from 'vue'
import { createIdempotencyKey, formatDateTime, resolveStatus } from '@pos-web/shared'

/**
 * 导出任务状态机（26 §export_task）：提交只拿任务号，生成完再下载。
 *
 * 传输层由调用方注入（op 走 /v1/admin/export，mch 走 /v1/mch/export），
 * 本组合式只负责轮询节奏、终态判定与下载。
 */

export interface ExportTaskRow {
  readonly export_no: string
  readonly export_type: string
  readonly row_cnt: number | null
  readonly status: string
  readonly created_at: string | null
  readonly finished_at: string | null
  readonly fail_reason?: string | null
}

export interface ExportTaskApi {
  submit(
    path: string,
    query: Readonly<Record<string, string | undefined>> | undefined,
    idempotencyKey: string
  ): Promise<ExportTaskRow>
  fetch(exportNo: string): Promise<ExportTaskRow>
  download(exportNo: string): Promise<Blob>
  /** 落盘交给端内实现：access 不碰 DOM。 */
  save(blob: Blob, filename: string): void
}

/** 与 PayExportTask 的入参同构；access 不 import ui，故在此声明。 */
export interface ExportTaskItemView {
  readonly exportNo: string
  readonly exportType: string
  readonly status: string
  readonly statusLabel: string
  readonly rowCount: number | null
  readonly createdAt: string
  readonly canDownload: boolean
  readonly note: string
}

export interface ExportTaskOptions {
  readonly pollMs?: number
  readonly maxPollMs?: number
}

const TERMINAL = new Set(['DONE', 'FAILED', 'EXPIRED'])

function errorOf(caught: unknown): string {
  if (caught instanceof Error) {
    const requestId =
      'requestId' in caught && typeof caught.requestId === 'string' ? caught.requestId : ''
    return requestId ? `${caught.message}（request_id：${requestId}）` : caught.message
  }
  return '操作失败，请稍后重试'
}

export function useExportTask(api: ExportTaskApi, options: ExportTaskOptions = {}) {
  const pollMs = options.pollMs ?? 3000
  const maxPollMs = options.maxPollMs ?? 60000

  const tasks = ref<readonly ExportTaskRow[]>([])
  const open = ref(false)
  const error = ref('')
  const timedOut = ref(false)
  const downloading = ref(false)
  let timer: ReturnType<typeof setTimeout> | null = null
  let stopped = false
  let startedAt = 0

  const items = computed<readonly ExportTaskItemView[]>(() =>
    tasks.value.map((task) => {
      const view = resolveStatus('exportTask', task.status)
      return {
        exportNo: task.export_no,
        exportType: task.export_type,
        status: task.status,
        statusLabel: view.label,
        rowCount: task.row_cnt,
        createdAt: formatDateTime(task.created_at),
        canDownload: task.status === 'DONE',
        note: task.status === 'FAILED' ? (task.fail_reason ?? '生成失败，可稍后重试') : ''
      }
    })
  )

  function stop(): void {
    stopped = true
    if (timer !== null) {
      clearTimeout(timer)
      timer = null
    }
  }

  function pending(): boolean {
    return tasks.value.some((task) => !TERMINAL.has(task.status))
  }

  async function refresh(): Promise<void> {
    const targets = tasks.value.filter((task) => !TERMINAL.has(task.status))
    if (targets.length === 0) {
      stop()
      return
    }
    const updated = await Promise.all(
      targets.map(async (task) => {
        try {
          return await api.fetch(task.export_no)
        } catch {
          return task
        }
      })
    )
    const byNo = new Map(updated.map((task) => [task.export_no, task]))
    tasks.value = tasks.value.map((task) => byNo.get(task.export_no) ?? task)
    if (!pending()) {
      stop()
      return
    }
    if (Date.now() - startedAt > maxPollMs) {
      timedOut.value = true
      stop()
      return
    }
    schedule()
  }

  function schedule(): void {
    if (stopped) return
    timer = setTimeout(() => {
      timer = null
      void refresh()
    }, pollMs)
  }

  function start(): void {
    stop()
    stopped = false
    startedAt = Date.now()
    timedOut.value = false
    schedule()
  }

  async function submit(
    path: string,
    query?: Readonly<Record<string, string | undefined>>
  ): Promise<void> {
    error.value = ''
    timedOut.value = false
    open.value = true
    try {
      const task = await api.submit(path, query, createIdempotencyKey())
      tasks.value = [task, ...tasks.value.filter((item) => item.export_no !== task.export_no)]
      if (!TERMINAL.has(task.status)) start()
    } catch (caught) {
      error.value = errorOf(caught)
    }
  }

  async function download(exportNo: string): Promise<void> {
    error.value = ''
    downloading.value = true
    try {
      const blob = await api.download(exportNo)
      api.save(blob, `${exportNo}.csv`)
    } catch (caught) {
      error.value = errorOf(caught)
    } finally {
      downloading.value = false
    }
  }

  onScopeDispose(stop)

  return { tasks, items, open, error, timedOut, downloading, submit, download, stop }
}
