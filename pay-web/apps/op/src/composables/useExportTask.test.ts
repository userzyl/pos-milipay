import { beforeEach, describe, expect, it, vi } from 'vitest'
import { effectScope } from 'vue'

/**
 * 组合式层只负责把 ExportButton 传来的 path 翻译成 export-center 的 code，
 * 并维持 access 层的轮询 / 下载状态机。10 条路径的逐条 URL/body 断言在
 * api/export-center.test.ts；这里断言的是"路径 → code → 传输层"这根链没接错。
 */
vi.mock('@/api/export-center', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/api/export-center')>()
  return {
    ...actual,
    submitExportTask: vi.fn(),
    fetchExportTaskDetail: vi.fn(),
    downloadExportTask: vi.fn(),
    saveBlob: vi.fn()
  }
})

import {
  EXPORT_ENDPOINTS,
  type ExportTaskRow,
  downloadExportTask,
  fetchExportTaskDetail,
  saveBlob,
  submitExportTask
} from '@/api/export-center'
import { useExportTask } from './useExportTask'

function taskRow(status: string, rowCount: number | null): ExportTaskRow {
  return {
    export_no: 'EXP_1',
    export_type: 'TRADE',
    export_name: '交易流水',
    status,
    row_count: rowCount,
    file_hash: null,
    expire_at: null,
    download_count: 0,
    operator: 'ops',
    created_at: '2026-12-07T10:00:00+08:00',
    filter_snapshot: '',
    watermark: ''
  }
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('useExportTask 导出任务链', () => {
  it('提交后轮询到 DONE，下载交给端内落盘', async () => {
    vi.useFakeTimers()
    try {
      vi.mocked(submitExportTask).mockResolvedValue(taskRow('PENDING', null))
      vi.mocked(fetchExportTaskDetail).mockResolvedValue(taskRow('DONE', 12))
      vi.mocked(downloadExportTask).mockResolvedValue(new Blob(['a,b']))

      const scope = effectScope()
      const api = scope.run(() => useExportTask())
      expect(api).toBeDefined()
      if (!api) return

      await api.submit('/v1/admin/trade/orders/export', { status: 'PAID' })
      expect(api.open.value).toBe(true)
      expect(api.items.value[0]?.canDownload).toBe(false)
      expect(vi.mocked(submitExportTask).mock.calls[0]?.[0]).toEqual({
        export_type: 'TRADE',
        filters: { status: 'PAID' }
      })
      expect(vi.mocked(submitExportTask).mock.calls[0]?.[1]).toEqual(expect.any(String))

      await vi.advanceTimersByTimeAsync(3000)
      expect(vi.mocked(fetchExportTaskDetail)).toHaveBeenCalledWith('EXP_1')
      expect(api.items.value[0]?.canDownload).toBe(true)
      expect(api.items.value[0]?.rowCount).toBe(12)

      await api.download('EXP_1')
      expect(vi.mocked(saveBlob)).toHaveBeenCalledWith(expect.any(Blob), 'EXP_1.csv')

      scope.stop()
    } finally {
      vi.useRealTimers()
    }
  })

  it('10 条域端点路径都反查到正确 code，不再拼 /export/{type}', async () => {
    vi.mocked(submitExportTask).mockResolvedValue(taskRow('DONE', 1))
    const scope = effectScope()
    const api = scope.run(() => useExportTask())
    if (!api) return

    const routed: string[] = []
    for (const [code, spec] of Object.entries(EXPORT_ENDPOINTS)) {
      vi.mocked(submitExportTask).mockClear()
      await api.submit(spec.path)
      const actual = vi.mocked(submitExportTask).mock.calls[0]?.[0].export_type
      expect(actual, spec.path).toBe(code)
      if (actual) routed.push(actual)
    }
    expect(routed).toHaveLength(10)
    scope.stop()
  })

  it('未登记路径（含旧拼法）当场给错因，不发请求', async () => {
    vi.mocked(submitExportTask).mockResolvedValue(taskRow('DONE', 1))
    const scope = effectScope()
    const api = scope.run(() => useExportTask())
    if (!api) return

    await api.submit('/v1/admin/export/TRADE_ORDER')
    expect(api.open.value).toBe(true)
    expect(api.error.value).toContain('端点未登记')
    expect(api.items.value).toHaveLength(0)
    expect(submitExportTask).not.toHaveBeenCalled()
    scope.stop()
  })

  it('提交失败只开抽屉并给错因，不伪造任务', async () => {
    vi.mocked(submitExportTask).mockRejectedValue(new Error('导出被拒绝'))
    const scope = effectScope()
    const api = scope.run(() => useExportTask())
    if (!api) return

    await api.submit('/v1/admin/dm/export')
    expect(api.open.value).toBe(true)
    expect(api.error.value).toContain('导出被拒绝')
    expect(api.items.value).toHaveLength(0)
    scope.stop()
  })
})
