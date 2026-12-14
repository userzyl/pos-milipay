import type { ChainVerifyResult, LogPage, LogRow, TraceChain } from '../log'
import { LOGS, minutesAgo } from './seed'

/**
 * 日志 fixtures：字段与后端 `LogQueryService` 的 record 序列化结果一致。
 *
 * 三条能力：
 * 1. 8 类日志按路径参数 category（或兼容历史 log_type）筛；
 * 2. trace_id 链路聚合；
 * 3. 哈希链校验：常规完好 / 传 broken_at（或第二参数）演示断链。
 *
 * 注意 seed 里仍是历史字段名（actor/target/created_at/log_type），
 * 只在**这一层**映射成后端口径，seed 不被改动。
 */

const DEFAULT_WINDOW_DAYS = 7
/** 后端服务层上限：单次 31 天、每页 200 条。 */
export const LOG_RANGE_MAX_DAYS = 31
const MAX_PAGE_SIZE = 200

type QuerySource =
  | URLSearchParams
  | Readonly<Record<string, unknown>>
  | {
      readonly query?: URLSearchParams
      readonly pathParams?: Readonly<Record<string, string>>
    }

/** 同时支持 URLSearchParams、普通对象、以及 fixture adapter 的 {query,pathParams}。 */
function readParam(source: QuerySource | null | undefined, key: string): string {
  if (!source) return ''
  if (source instanceof URLSearchParams) return source.get(key) ?? ''
  const holder = source as Readonly<Record<string, unknown>>
  const query = holder['query']
  if (query instanceof URLSearchParams) {
    const fromQuery = query.get(key)
    if (fromQuery !== null && fromQuery !== '') return fromQuery
  }
  const pathParams = holder['pathParams']
  if (pathParams && typeof pathParams === 'object') {
    const fromPath = (pathParams as Readonly<Record<string, string>>)[key]
    if (typeof fromPath === 'string' && fromPath) return fromPath
  }
  const own = holder[key]
  if (own === undefined || own === null) return ''
  return typeof own === 'string' ? own : String(own)
}

function toMs(value: string): number {
  if (!value) return Number.NaN
  return Date.parse(value)
}

const MODULE_BY_TYPE: Readonly<Record<string, string>> = {
  OP: 'GOVERN',
  LOGIN: 'AUTH',
  API: 'OPEN_API',
  ACCESS: 'ACCESS_CONTROL',
  ROUTE_DECISION: 'ROUTE',
  ACT_AS: 'IMPERSONATION',
  VIEW_AS: 'IMPERSONATION',
  EXPORT: 'EXPORT'
}

/** seed 行 → 后端 LogEntry 口径。 */
function toLogRow(index: number, row: (typeof LOGS)[number]): LogRow {
  return {
    id: index + 1,
    log_no: row.log_no,
    tenant_id: row.tenant_id,
    operator: row.actor,
    module: MODULE_BY_TYPE[row.log_type] ?? 'GOVERN',
    action: row.action,
    target_ref: row.target,
    result: row.result === 'DENY' ? 'DENY' : 'OK',
    trace_id: row.trace_id,
    client_ip: `203.0.113.${(Number(row.log_no.slice(-3)) % 200) + 10}`,
    occurred_at: row.created_at,
    prev_hash: row.prev_hash,
    curr_hash: row.curr_hash
  }
}

/**
 * 检索日志。category 从路径参数或 query 取；兼容历史 log_type。
 * 后端超 31 天会直接报错，fixtures 这里收敛到上限，便于本地演示不中断。
 */
export function queryLogs(source: QuerySource): LogPage {
  const category = readParam(source, 'category') || readParam(source, 'log_type')
  const fromRaw = readParam(source, 'from') || readParam(source, 'range_start')
  const toRaw = readParam(source, 'to') || readParam(source, 'range_end')
  const end = toRaw ? toMs(toRaw) : Date.now()
  let start = fromRaw ? toMs(fromRaw) : end - DEFAULT_WINDOW_DAYS * 86_400_000
  if (!Number.isNaN(start) && !Number.isNaN(end) && end - start > LOG_RANGE_MAX_DAYS * 86_400_000) {
    start = end - LOG_RANGE_MAX_DAYS * 86_400_000
  }

  const keyword = readParam(source, 'keyword').trim().toLowerCase()
  const operator = (readParam(source, 'operator') || readParam(source, 'actor'))
    .trim()
    .toLowerCase()
  const module = readParam(source, 'module').trim().toLowerCase()
  const action = readParam(source, 'action').trim().toLowerCase()
  const result = readParam(source, 'result').trim()

  // category 以 seed 的 log_type 为准：ACT_AS / VIEW_AS 都映射到 IMPERSONATION 模块，
  // 用 module 反查会把两类混在一起。
  const matched = LOGS.map((seed, index) => ({ seed, row: toLogRow(index, seed) }))
    .filter(({ seed, row }) => {
      const at = toMs(row.occurred_at)
      if (!Number.isNaN(start) && at < start) return false
      if (!Number.isNaN(end) && at > end) return false
      if (category && seed.log_type !== category) return false
      if (result && row.result !== result) return false
      if (operator && !row.operator.toLowerCase().includes(operator)) return false
      if (module && !row.module.toLowerCase().includes(module)) return false
      if (action && !row.action.toLowerCase().includes(action)) return false
      if (keyword) {
        const haystack = `${row.action} ${row.module} ${row.target_ref} ${row.trace_id} ${row.log_no}`
        if (!haystack.toLowerCase().includes(keyword)) return false
      }
      return true
    })
    .map(({ row }) => row)

  matched.sort((left, right) => toMs(right.occurred_at) - toMs(left.occurred_at))

  const pageRaw = Number(readParam(source, 'page'))
  const sizeRaw = Number(readParam(source, 'size'))
  const page = Number.isFinite(pageRaw) && pageRaw > 0 ? Math.floor(pageRaw) : 1
  const size = Number.isFinite(sizeRaw) && sizeRaw > 0
    ? Math.min(Math.floor(sizeRaw), MAX_PAGE_SIZE)
    : 20
  const offset = (page - 1) * size

  return {
    list: matched.slice(offset, offset + size),
    total: matched.length,
    has_more: offset + size < matched.length
  }
}

/**
 * 单条详情（后端 GET `/v1/admin/logs/{category}/detail?id=...`）。
 * 同时接受后端数字 id 与历史 log_no，方便 fixtures 路由直接透传 query.id。
 */
export function queryLogDetail(logNoOrId: string): LogRow | null {
  const byNo = LOGS.findIndex((row) => row.log_no === logNoOrId)
  const id = Number(logNoOrId)
  const index = byNo >= 0
    ? byNo
    : Number.isInteger(id) && id >= 1 && id <= LOGS.length
      ? id - 1
      : -1
  const seed = LOGS[index]
  return seed ? toLogRow(index, seed) : null
}

/** 后端 TraceView 口径：module/action/result/target_ref/occurred_at/elapsed_ms。 */
export function queryTrace(traceId: string): TraceChain {
  const hit = LOGS.find((row) => row.trace_id === traceId)
  return {
    trace_id: traceId,
    nodes: [
      {
        module: 'ORDER',
        action: 'PAY_CREATE',
        result: 'OK',
        target_ref: hit?.target ?? 'P20261208170006',
        occurred_at: minutesAgo(62),
        elapsed_ms: 12
      },
      {
        module: 'ROUTE',
        action: 'ROUTE_DECIDE',
        result: 'OK',
        target_ref: 'A-001',
        occurred_at: minutesAgo(62),
        elapsed_ms: 4
      },
      {
        module: 'CHANNEL',
        action: 'CHANNEL_REQUEST',
        result: 'OK',
        target_ref: hit?.target ?? 'WXPAY',
        occurred_at: minutesAgo(62),
        elapsed_ms: 208
      },
      {
        module: 'CALLBACK',
        action: 'CALLBACK_PENDING',
        result: 'SKIP',
        target_ref: hit?.target ?? 'P20261208170006',
        occurred_at: minutesAgo(61),
        elapsed_ms: 0
      },
      {
        module: 'LEDGER',
        action: 'STATE_CONVERGE',
        result: 'SKIP',
        target_ref: hit?.target ?? 'P20261208170006',
        occurred_at: minutesAgo(61),
        elapsed_ms: 6
      }
    ]
  }
}

/**
 * 哈希链校验（后端 ChainCheck）。
 *
 * `tenant_id` 从 URLSearchParams / {query,pathParams} / 普通对象读取；
 * 直接传字符串则按租户号处理。第二参数或 query 的 broken_at 可演示断链。
 */
export function verifyChain(
  input?: string | QuerySource | null,
  brokenAt?: string | null
): ChainVerifyResult {
  const tenantId = typeof input === 'string'
    ? input
    : readParam(input as QuerySource | null, 'tenant_id') || '0'
  const brokenInput = brokenAt ?? readParam(input as QuerySource | null, 'broken_at')
  const brokenNo = brokenInput ? Number(brokenInput) : Number.NaN
  const hasBreak = Boolean(brokenInput) && Number.isFinite(brokenNo)

  return {
    tenant_id: tenantId,
    checked_count: LOGS.length,
    intact: !hasBreak,
    broken_at_log_no: hasBreak ? brokenNo : null,
    message: hasBreak ? `哈希不匹配：log_no=${brokenInput}` : '校验通过'
  }
}
