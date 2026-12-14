import type { PageResult } from '@pos-web/request'
import { http } from './instance'

/**
 * 统一导出中心（需求 §3.12.3，P-OP-24）。
 *
 * 这一页不是"再做一个导出按钮"，而是把导出契约的六条硬规则做成可见界面：
 * ① ≤ 5000 行同步下载、> 5000 行走异步任务；
 * ② 下载链接 7 天有效，过期需重新导出；
 * ③ 每个文件带哈希，可核对；④ 下载次数逐次累计；
 * ⑤ 水印写入首行与页脚（导出人 + 导出时间 + 任务号）；
 * ⑥ 同一筛选 + 同一操作人 5 分钟内重复提交返回同一任务，不重复生成文件。
 *
 * 后端事实（ExportAdminController.java:54-132）只有 10 个按域拆分的导出端点，
 * 没有 /v1/admin/export/tasks 列表端点，也没有 MAPPING_LIST / KYC_LIST / AUDIT_LOG
 * 对应的导出端点。这里按真实契约把 code → 路径 + 请求体构造显式列出来，
 * 不再用 `/v1/admin/export/${export_type}` 拼路径，也不再发不存在的列表请求。
 */

export const EXPORT_SYNC_ROW_LIMIT = 5000
export const EXPORT_VALID_DAYS = 7
export const EXPORT_IDEMPOTENT_MINUTES = 5

/**
 * 后端 ExportAdminController 没有列表端点；fetchExportTasks 因此不发假请求。
 * 页面据此给出「接口未就绪」空态，而不是把空数组伪装成"没有任务"。
 */
export const EXPORT_TASK_LIST_AVAILABLE = false

/** 导出类型白名单：列的是后端 ExportDataApi 的 kind（也是任务上的 exportType）。 */
export interface ExportTypeMeta {
  readonly code: string
  readonly label: string
  readonly hint: string
}

/**
 * code 与后端 `ExportDataApi.*` / `ExportTaskPO.exportType` 一致，
 * 不再使用 TRADE_ORDER / SETTLE_ORDER / SOURCE_LIST 这类与任务记录对不上的旧码。
 * MAPPING_LIST / KYC_LIST / AUDIT_LOG 无后端端点，已从白名单移除。
 */
export const EXPORT_TYPES: readonly ExportTypeMeta[] = [
  {
    code: 'TRADE',
    label: '交易流水',
    hint: '成本、平台净利、渠道密钥永不导出；卡号与手机号按 §3.8 脱敏'
  },
  {
    code: 'SETTLE',
    label: '结算单',
    hint: '按租户 / 状态 / 账期筛选；后端落库的是同一份筛选 JSON，便于复现'
  },
  {
    code: 'TENANTS',
    label: '租户台账',
    hint: '按租户状态导出；租户维度数据受平台数据域隔离约束'
  },
  {
    code: 'BILLS',
    label: '订阅账单',
    hint: '按租户与账期导出；金额字段与账单列表口径一致'
  },
  {
    code: 'RENEWALS',
    label: '订阅续约',
    hint: '后端该端点不接收筛选参数，导出全量续约记录'
  },
  {
    code: 'CHANNELS',
    label: '渠道清单',
    hint: '渠道密钥等凭证类字段永不导出'
  },
  {
    code: 'SOURCES',
    label: '号源清单',
    hint: '按渠道筛选；凭证类字段永不导出，只导到期日与状态（§4.10.5）'
  },
  {
    code: 'SERVICE_PROVIDERS',
    label: '服务商台账',
    hint: '按服务商状态导出；资质扫描件不在导出范围'
  },
  {
    code: 'MERCHANTS',
    label: '间连商户台账',
    hint: '按商户状态导出；密钥与证书不随台账导出'
  },
  {
    code: 'DIRECT_MERCHANTS',
    label: '直连商户台账',
    hint: '按商户状态导出；直连归属与建档信息以平台记录为准'
  },
  {
    code: 'ALLOCATIONS',
    label: '号源分配关系',
    hint: '按号源筛选；记录导出人与用途由导出审计承担（§4.10.5）'
  },
  {
    code: 'CREDENTIALS_EXPIRING',
    label: '凭证到期清单',
    hint: '只导到期日与状态，密钥/证书明文物理排除（§4.10.5 / §4.12.2）'
  }
]

/** 一个筛选控件：input 是接受的入参别名（首项用于表单绑定），wire 是后端字段名。 */
export interface ExportFieldSpec {
  readonly input: readonly string[]
  readonly wire: string
  readonly label: string
  readonly placeholder: string
}

/**
 * 显式端点映射：code → 后端路径 + 请求形态 + 字段构造。
 *
 * mode='json'   → DTO 走请求体（TradeExportRequest 等 record）
 * mode='query'  → 后端用 @RequestParam，必须拼在 URL 上（source / sp / mch / dm）
 * mode='none'   → 后端不接受任何参数，空 body
 */
export interface ExportEndpointSpec {
  readonly code: string
  readonly path: string
  readonly mode: 'json' | 'query' | 'none'
  readonly fields: readonly ExportFieldSpec[]
}

function field(
  input: readonly string[],
  wire: string,
  label: string,
  placeholder: string
): ExportFieldSpec {
  return { input, wire, label, placeholder }
}

const TENANT_ID = field(['tenantId', 'tenant_id'], 'tenantId', '租户 ID', '如 T001')
const STATUS = field(['status'], 'status', '状态', '如 PAID / DONE')
const MCH_NO = field(['mchNo', 'mch_no'], 'mchNo', '商户号', '如 MCH001')
const PAY_NO = field(['payNo', 'pay_no'], 'payNo', '支付单号', '如 PAY001')
const PERIOD = field(['period'], 'period', '账期', '如 2026-12')
const CHANNEL_CODE = field(
  ['channelCode', 'channel_code'],
  'channel_code',
  '渠道编码',
  '如 WECHAT'
)
const SOURCE_NO = field(['sourceNo', 'source_no'], 'source_no', '号源编号', '如 SRC001')
const QUERY_TENANT_ID = field(
  ['tenantId', 'tenant_id'],
  'tenant_id',
  '租户 ID',
  '如 T001'
)
const EXPIRING_DAYS = field(['days'], 'days', '到期天数窗口', '默认 30')

export const EXPORT_ENDPOINTS: Readonly<Record<string, ExportEndpointSpec>> = {
  TRADE: {
    code: 'TRADE',
    path: '/v1/admin/trade/orders/export',
    mode: 'json',
    fields: [TENANT_ID, STATUS, MCH_NO, PAY_NO]
  },
  SETTLE: {
    code: 'SETTLE',
    path: '/v1/admin/settle/orders/export',
    mode: 'json',
    fields: [TENANT_ID, STATUS, PERIOD]
  },
  TENANTS: {
    code: 'TENANTS',
    path: '/v1/admin/govern/tenants/export',
    mode: 'json',
    fields: [STATUS]
  },
  BILLS: {
    code: 'BILLS',
    path: '/v1/admin/govern/saas/bills/export',
    mode: 'json',
    fields: [TENANT_ID, PERIOD]
  },
  RENEWALS: {
    code: 'RENEWALS',
    path: '/v1/admin/govern/saas/renewals/export',
    mode: 'none',
    fields: []
  },
  CHANNELS: {
    code: 'CHANNELS',
    path: '/v1/admin/channel/export',
    mode: 'none',
    fields: []
  },
  SOURCES: {
    code: 'SOURCES',
    path: '/v1/admin/source/export',
    mode: 'query',
    fields: [CHANNEL_CODE]
  },
  SERVICE_PROVIDERS: {
    code: 'SERVICE_PROVIDERS',
    path: '/v1/admin/sp/export',
    mode: 'query',
    fields: [STATUS]
  },
  MERCHANTS: {
    code: 'MERCHANTS',
    path: '/v1/admin/mch/export',
    mode: 'query',
    fields: [STATUS]
  },
  DIRECT_MERCHANTS: {
    code: 'DIRECT_MERCHANTS',
    path: '/v1/admin/dm/export',
    mode: 'query',
    fields: [STATUS]
  },
  ALLOCATIONS: {
    code: 'ALLOCATIONS',
    path: '/v1/admin/source/allocation/export',
    mode: 'query',
    fields: [SOURCE_NO]
  },
  CREDENTIALS_EXPIRING: {
    code: 'CREDENTIALS_EXPIRING',
    path: '/v1/admin/source/credential/expiring/export',
    mode: 'query',
    fields: [QUERY_TENANT_ID, EXPIRING_DAYS]
  }
}

export function resolveExportEndpoint(code: string): ExportEndpointSpec | undefined {
  return EXPORT_ENDPOINTS[code]
}

/** 页面上的通用 ExportButton 传的是路径；反查到 code 后再走同一份映射。 */
export function findExportEndpointByPath(path: string): ExportEndpointSpec | undefined {
  return Object.values(EXPORT_ENDPOINTS).find((spec) => spec.path === path)
}

/** 只取后端 DTO 认识的字段，空串一律不传，避免把"未筛选"变成"筛选为空"。 */
export function buildExportRequest(
  spec: ExportEndpointSpec,
  input: Readonly<Record<string, string | undefined>>
): { readonly body?: Record<string, string>; readonly query?: Record<string, string> } {
  const body: Record<string, string> = {}
  const query: Record<string, string> = {}
  for (const item of spec.fields) {
    let value = ''
    for (const key of item.input) {
      const raw = input[key]
      if (raw !== undefined && raw.trim() !== '') {
        value = raw.trim()
        break
      }
    }
    if (!value) continue
    if (spec.mode === 'json') body[item.wire] = value
    else if (spec.mode === 'query') query[item.wire] = value
  }
  return {
    body: spec.mode === 'json' ? body : undefined,
    query: spec.mode === 'query' ? query : undefined
  }
}

function withQuery(path: string, query?: Readonly<Record<string, string>>): string {
  if (!query) return path
  const params = new URLSearchParams()
  for (const [key, value] of Object.entries(query)) params.set(key, value)
  const suffix = params.toString()
  return suffix ? `${path}?${suffix}` : path
}

/**
 * 后端 ExportTaskVo 是 camelCase（exportNo / rowCnt / filterJson / createdBy），
 * 离线 fixtures 是 snake_case；两者都收敛到页面使用的这一份结构。
 *
 * 缺口：后端 VO 未暴露 fileHash / expireAt / downloadCount / watermark，
 * 这几列在真实详情里只能显示空值，不做伪造。
 */
export interface ExportTaskRow {
  readonly export_no: string
  readonly export_type: string
  readonly export_name: string
  readonly status: string
  readonly row_count: number | null
  readonly file_hash: string | null
  readonly expire_at: string | null
  readonly download_count: number
  readonly operator: string
  readonly created_at: string
  readonly filter_snapshot: string
  readonly watermark: string
}

function asText(value: unknown): string {
  return typeof value === 'string' ? value : ''
}

function asNullableText(value: unknown): string | null {
  return typeof value === 'string' && value !== '' ? value : null
}

function asNumber(value: unknown): number | null {
  return typeof value === 'number' && Number.isFinite(value) ? value : null
}

export function normalizeExportTaskRow(raw: unknown): ExportTaskRow {
  const source: Readonly<Record<string, unknown>> =
    raw !== null && typeof raw === 'object' ? (raw as Readonly<Record<string, unknown>>) : {}
  const code = asText(source['exportType'] ?? source['export_type'])
  const label =
    EXPORT_TYPES.find((meta) => meta.code === code)?.label ||
    asText(source['export_name']) ||
    code
  return {
    export_no: asText(source['exportNo'] ?? source['export_no']),
    export_type: code,
    export_name: label,
    status: asText(source['status']),
    row_count: asNumber(source['rowCnt'] ?? source['row_count']),
    file_hash: asNullableText(source['fileHash'] ?? source['file_hash']),
    expire_at: asNullableText(source['expireAt'] ?? source['expire_at']),
    download_count: asNumber(source['downloadCount'] ?? source['download_count']) ?? 0,
    operator: asText(source['createdBy'] ?? source['operator']),
    created_at: asText(source['createdAt'] ?? source['created_at']),
    filter_snapshot: asText(source['filterJson'] ?? source['filter_snapshot']),
    watermark: asText(source['watermark'])
  }
}

export interface ExportTaskQuery {
  readonly status?: string
  readonly export_type?: string
  readonly page?: number
  readonly page_size?: number
}

/**
 * 列表接口在后端不存在（ExportAdminController 只有按任务号查询的详情）。
 * 保留函数签名供页面调用，但**不发请求**：空结果必须在 UI 上归因到"接口未就绪"，
 * 而不是让你看起来像"没有任务"。
 */
export function fetchExportTasks(query: ExportTaskQuery): Promise<PageResult<ExportTaskRow>> {
  void query
  return Promise.resolve({ list: [], total: 0, has_more: false })
}

export interface SubmitExportPayload {
  readonly export_type: string
  /** 后端 DTO / @RequestParam 认识的筛选字段，键名见 EXPORT_ENDPOINTS[code].fields。 */
  readonly filters?: Readonly<Record<string, string | undefined>>
  /** 保留给调用方做本地记录；后端各域 DTO 均不含该字段，不会随请求发出。 */
  readonly filter_snapshot?: string
  /** 同上：后端 controller 固定传 purpose=null，当前不做前端伪造。 */
  readonly purpose?: string
}

/**
 * 提交导出：按显式映射发到真实端点。
 *
 * 幂等键仍随请求头带上（后端当前按 filterJson + 操作人 + 5 分钟时间片自行计算，
 * 不读前端头）；保留是为了兼容传输层契约，不把它当幂等保证。
 */
export function submitExportTask(
  payload: SubmitExportPayload,
  idempotencyKey: string
): Promise<ExportTaskRow> {
  const spec = EXPORT_ENDPOINTS[payload.export_type]
  if (!spec) {
    return Promise.reject(new Error(`导出类型 ${payload.export_type} 没有后端端点，不能提交`))
  }
  const request = buildExportRequest(spec, payload.filters ?? {})
  return http
    .post<unknown>(withQuery(spec.path, request.query), request.body, { idempotencyKey })
    .then(normalizeExportTaskRow)
}

export function fetchExportTaskDetail(exportNo: string): Promise<ExportTaskRow> {
  return http
    .get<unknown>(`/v1/admin/export/${encodeURIComponent(exportNo)}`)
    .then(normalizeExportTaskRow)
}

export function downloadExportTask(exportNo: string): Promise<Blob> {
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

/**
 * 后端状态直出：ExportTaskPO 实际落 PENDING / RUNNING / DONE / FAILED，
 * shared 的 exportTask 字典已经覆盖这四种。旧的 `SUCCESS → DONE` 补丁是基于
 * 不存在的后端状态，已移除；未知状态原样透出，避免把契约漂移藏起来。
 */
export function normalizeExportStatus(code: string): string {
  return code
}

/** 同步 / 异步的判定与提示文案：> 5000 行必须走异步，且要说清"去哪儿看进度"。 */
export function exportModeHint(rowCount: number | null): {
  readonly sync: boolean
  readonly text: string
} {
  if (rowCount === null) {
    return {
      sync: false,
      text: `行数未知，按异步任务处理：超过 ${EXPORT_SYNC_ROW_LIMIT} 行不会阻塞页面，生成完成后在下方任务列表下载`
    }
  }
  return rowCount <= EXPORT_SYNC_ROW_LIMIT
    ? {
        sync: true,
        text: `预计 ${rowCount} 行，不超过 ${EXPORT_SYNC_ROW_LIMIT} 行阈值，可同步下载`
      }
    : {
        sync: false,
        text: `预计 ${rowCount} 行，超过 ${EXPORT_SYNC_ROW_LIMIT} 行阈值，转异步任务生成`
      }
}
