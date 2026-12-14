import { beforeEach, describe, expect, it, vi } from 'vitest'

/**
 * 导出中心的契约（需求 §3.12.3 + ExportAdminController.java 实测）。
 *
 * 这些断言锁的是**两端约定的边界**，不是实现细节：
 * - 10 条域端点逐条对应后端 route + DTO / @RequestParam，多一条少一条都是契约漂移；
 * - 5000 / 7 天 / 5 分钟是对外承诺，边界值 5000 必须算同步；
 * - 后端没有列表端点，前端不许发假请求把空结果伪装成"没有任务"。
 */

vi.mock('./instance', () => ({
  http: {
    get: vi.fn(),
    post: vi.fn(),
    getPage: vi.fn(),
    download: vi.fn()
  }
}))

import { http } from './instance'
import {
  EXPORT_ENDPOINTS,
  EXPORT_IDEMPOTENT_MINUTES,
  EXPORT_SYNC_ROW_LIMIT,
  EXPORT_TASK_LIST_AVAILABLE,
  EXPORT_TYPES,
  EXPORT_VALID_DAYS,
  buildExportRequest,
  exportModeHint,
  fetchExportTasks,
  findExportEndpointByPath,
  normalizeExportStatus,
  normalizeExportTaskRow,
  resolveExportEndpoint,
  submitExportTask
} from './export-center'

interface ExpectedRoute {
  readonly code: string
  readonly path: string
  readonly mode: 'json' | 'query' | 'none'
  readonly body?: Record<string, string>
  readonly query?: Record<string, string>
}

/** 10 条逐条写死：这是后端 ExportAdminController:54-132 的实测路由表。 */
const EXPECTED_ROUTES: readonly ExpectedRoute[] = [
  {
    code: 'TRADE',
    path: '/v1/admin/trade/orders/export',
    mode: 'json',
    body: { tenantId: 'T1', status: 'PAID', mchNo: 'M1', payNo: 'P1' }
  },
  {
    code: 'SETTLE',
    path: '/v1/admin/settle/orders/export',
    mode: 'json',
    body: { tenantId: 'T1', status: 'PAID', period: '2026-12' }
  },
  {
    code: 'TENANTS',
    path: '/v1/admin/govern/tenants/export',
    mode: 'json',
    body: { status: 'PAID' }
  },
  {
    code: 'BILLS',
    path: '/v1/admin/govern/saas/bills/export',
    mode: 'json',
    body: { tenantId: 'T1', period: '2026-12' }
  },
  { code: 'RENEWALS', path: '/v1/admin/govern/saas/renewals/export', mode: 'none' },
  { code: 'CHANNELS', path: '/v1/admin/channel/export', mode: 'none' },
  {
    code: 'SOURCES',
    path: '/v1/admin/source/export',
    mode: 'query',
    query: { channel_code: 'WECHAT' }
  },
  {
    code: 'SERVICE_PROVIDERS',
    path: '/v1/admin/sp/export',
    mode: 'query',
    query: { status: 'PAID' }
  },
  { code: 'MERCHANTS', path: '/v1/admin/mch/export', mode: 'query', query: { status: 'PAID' } },
  {
    code: 'DIRECT_MERCHANTS',
    path: '/v1/admin/dm/export',
    mode: 'query',
    query: { status: 'PAID' }
  }
]

/** 同时含 camelCase 与 snake_case 别名：验证别名优先级与"只取 DTO 认识字段"。 */
const SAMPLE_FILTERS: Readonly<Record<string, string | undefined>> = {
  tenantId: 'T1',
  tenant_id: 'T2',
  status: 'PAID',
  mchNo: 'M1',
  mch_no: 'M2',
  payNo: 'P1',
  pay_no: 'P2',
  period: '2026-12',
  channelCode: 'WECHAT',
  channel_code: 'IGNORED',
  keyword: 'NOT_A_DTO_FIELD',
  purpose: 'NOT_A_DTO_FIELD'
}

const DONE_ROW = {
  exportNo: 'EX_1',
  exportType: 'TRADE',
  status: 'DONE',
  rowCnt: 12,
  createdBy: 'admin',
  createdAt: '2026-12-08T10:00:00+08:00'
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('导出阈值常量', () => {
  it('三条对外承诺的数值不能随手改', () => {
    expect(EXPORT_SYNC_ROW_LIMIT).toBe(5000)
    expect(EXPORT_VALID_DAYS).toBe(7)
    expect(EXPORT_IDEMPOTENT_MINUTES).toBe(5)
  })
})

describe('同步 / 异步判定', () => {
  it('边界 5000 行走同步（等于阈值算同步）', () => {
    const result = exportModeHint(5000)
    expect(result.sync).toBe(true)
    expect(result.text).toContain('5000')
  })

  it('5001 行走异步（错一位就会让页面卡住）', () => {
    const result = exportModeHint(5001)
    expect(result.sync).toBe(false)
    expect(result.text).toContain('异步')
  })

  it('0 行也走同步（空结果不必异步）', () => {
    expect(exportModeHint(0).sync).toBe(true)
  })

  it('行数未知一律按异步——不能拿"未知"当"很小"', () => {
    const result = exportModeHint(null)
    expect(result.sync).toBe(false)
    expect(result.text).toContain('任务列表')
  })

  it('提示文案始终包含具体阈值，让人知道线在哪', () => {
    expect(exportModeHint(100).text).toContain('5000')
    expect(exportModeHint(9000).text).toContain('5000')
    expect(exportModeHint(null).text).toContain('5000')
  })
})

describe('10 条域端点映射', () => {
  it('逐条核对路径、请求形态与 body / query 构造', () => {
    expect(Object.keys(EXPORT_ENDPOINTS)).toHaveLength(10)
    for (const expected of EXPECTED_ROUTES) {
      const spec = resolveExportEndpoint(expected.code)
      expect(spec, expected.code).toBeDefined()
      if (!spec) continue
      expect(spec.path, expected.code).toBe(expected.path)
      expect(spec.mode, expected.code).toBe(expected.mode)

      const request = buildExportRequest(spec, SAMPLE_FILTERS)
      expect(request.body, expected.code).toEqual(expected.body)
      expect(request.query, expected.code).toEqual(expected.query)
    }
  })

  it('路径反查唯一命中同一条映射（ExportButton 传 path 的场景）', () => {
    for (const expected of EXPECTED_ROUTES) {
      expect(findExportEndpointByPath(expected.path)?.code, expected.path).toBe(expected.code)
    }
  })

  it('白名单恰好是这 10 个 code，且每个都有端点', () => {
    expect(EXPORT_TYPES.map((meta) => meta.code).sort()).toEqual(
      EXPECTED_ROUTES.map((route) => route.code).sort()
    )
    for (const meta of EXPORT_TYPES) {
      expect(resolveExportEndpoint(meta.code), meta.code).toBeDefined()
    }
  })

  it('无后端端点的三个类型不在白名单，旧 code 也不再出现', () => {
    const codes = EXPORT_TYPES.map((meta) => meta.code)
    for (const removed of ['MAPPING_LIST', 'KYC_LIST', 'AUDIT_LOG']) {
      expect(codes).not.toContain(removed)
      expect(resolveExportEndpoint(removed)).toBeUndefined()
    }
    for (const stale of ['TRADE_ORDER', 'SETTLE_ORDER', 'SOURCE_LIST']) {
      expect(codes).not.toContain(stale)
    }
  })

  it('无参数端点不接受伪造筛选字段', () => {
    for (const code of ['RENEWALS', 'CHANNELS']) {
      const spec = resolveExportEndpoint(code)
      expect(spec).toBeDefined()
      if (!spec) continue
      expect(buildExportRequest(spec, SAMPLE_FILTERS)).toEqual({ body: undefined, query: undefined })
    }
  })
})

describe('提交请求', () => {
  it('JSON DTO 域：body 只含后端 record 字段', async () => {
    vi.mocked(http.post).mockResolvedValue(DONE_ROW)
    const row = await submitExportTask(
      { export_type: 'TRADE', filters: SAMPLE_FILTERS, purpose: '对账', filter_snapshot: '备注' },
      'idem-1'
    )
    expect(http.post).toHaveBeenCalledWith(
      '/v1/admin/trade/orders/export',
      { tenantId: 'T1', status: 'PAID', mchNo: 'M1', payNo: 'P1' },
      { idempotencyKey: 'idem-1' }
    )
    expect(row.export_no).toBe('EX_1')
  })

  it('@RequestParam 域：参数拼到 URL，不发 body', async () => {
    vi.mocked(http.post).mockResolvedValue({ ...DONE_ROW, exportType: 'SOURCES' })
    await submitExportTask(
      { export_type: 'SOURCES', filters: { channelCode: 'WECHAT' } },
      'idem-2'
    )
    expect(http.post).toHaveBeenCalledWith(
      '/v1/admin/source/export?channel_code=WECHAT',
      undefined,
      { idempotencyKey: 'idem-2' }
    )
  })

  it('无参数端点发空请求', async () => {
    vi.mocked(http.post).mockResolvedValue({ ...DONE_ROW, exportType: 'CHANNELS' })
    await submitExportTask({ export_type: 'CHANNELS', filters: SAMPLE_FILTERS }, 'idem-3')
    expect(http.post).toHaveBeenCalledWith('/v1/admin/channel/export', undefined, {
      idempotencyKey: 'idem-3'
    })
  })

  it('未知类型直接拒绝，不发请求', async () => {
    await expect(
      submitExportTask({ export_type: 'MAPPING_LIST' }, 'idem-4')
    ).rejects.toThrow('没有后端端点')
    expect(http.post).not.toHaveBeenCalled()
  })
})

describe('任务列表：后端无端点', () => {
  it('不发假请求，返回显式空页', async () => {
    expect(EXPORT_TASK_LIST_AVAILABLE).toBe(false)
    const result = await fetchExportTasks({ status: 'DONE', export_type: 'TRADE', page: 1 })
    expect(result).toEqual({ list: [], total: 0, has_more: false })
    expect(http.getPage).not.toHaveBeenCalled()
  })
})

describe('状态与响应归一', () => {
  it('后端状态直出，不把 SUCCESS 硬塞成 DONE', () => {
    for (const code of ['PENDING', 'RUNNING', 'DONE', 'FAILED', 'SUCCESS', 'FUTURE']) {
      expect(normalizeExportStatus(code)).toBe(code)
    }
  })

  it('camelCase VO（真实后端）归一到页面结构', () => {
    const row = normalizeExportTaskRow(DONE_ROW)
    expect(row).toMatchObject({
      export_no: 'EX_1',
      export_type: 'TRADE',
      export_name: '交易流水',
      status: 'DONE',
      row_count: 12,
      operator: 'admin',
      filter_snapshot: ''
    })
    // 后端 VO 未暴露这些字段，不能伪造
    expect(row.file_hash).toBeNull()
    expect(row.expire_at).toBeNull()
    expect(row.download_count).toBe(0)
    expect(row.watermark).toBe('')
  })

  it('snake_case（离线 fixtures）仍可归一', () => {
    const row = normalizeExportTaskRow({
      export_no: 'EX_2',
      export_type: 'TRADE_ORDER',
      status: 'RUNNING',
      row_cnt: null,
      file_hash: 'sha256:abc',
      download_count: 3,
      operator: 'ops'
    })
    expect(row.export_no).toBe('EX_2')
    expect(row.export_type).toBe('TRADE_ORDER')
    expect(row.row_count).toBeNull()
    expect(row.file_hash).toBe('sha256:abc')
    expect(row.download_count).toBe(3)
    expect(row.operator).toBe('ops')
  })
})
