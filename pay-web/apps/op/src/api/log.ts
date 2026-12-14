import { http } from './instance'

/**
 * 日志中心（需求 §15.6，OP-K2 / AUD-16）。
 *
 * 契约以 `LogQueryController.java` / `LogQueryService.java` 为准：
 * - 检索：GET `/v1/admin/logs/{category}`，类别是**路径参数**；
 * - 链路：GET `/v1/admin/logs/trace/{traceId}`，traceId 是**路径参数**；
 * - 哈希链：GET `/v1/admin/logs/chain/verify?tenant_id=...`，tenant_id 必填。
 *
 * 后端 Jackson 全局 `SNAKE_CASE`，所以下面的字段/参数一律 snake_case；
 * 时间参数是 `LocalDateTime`，必须用不带时区的 `YYYY-MM-DDTHH:mm:ss`，
 * 不能给 `toISOString()` 的 `Z` 后缀（Spring 的 ISO_LOCAL_DATE_TIME 不接受）。
 */

/** 后端 `LogQueryService.Category` 全量枚举，顺序即页签顺序（8 类）。 */
export type LogCategory =
  | 'OP'
  | 'LOGIN'
  | 'API'
  | 'ACCESS'
  | 'ROUTE_DECISION'
  | 'ACT_AS'
  | 'VIEW_AS'
  | 'EXPORT'
  | 'CHANNEL_INTERACTION'
  | 'CALLBACK'
  | 'QUERY_TRACE'
  | 'JOB'
  | 'FUND_OP'
  | 'SECURITY'

/** 兼容旧调用名；取值集合与后端 Category 完全一致。 */
export type LogType = LogCategory

export interface LogTypeMeta {
  readonly code: LogCategory
  readonly label: string
  readonly retention: string
  readonly scope: string
  readonly permission: string
}

/**
 * 8 类日志共用 `gov.audit.log.search`（后端 search 方法上的 `@RequirePermission`）。
 * 原先给 ROUTE_DECISION 挂的 `route.decision.read` 后端并不认，会让有审计权限的人看不到页签。
 */
export const LOG_TYPE_META: readonly LogTypeMeta[] = [
  {
    code: 'OP',
    label: '操作日志',
    retention: '5 年',
    scope: '平台审计；租户管理员（自家）',
    permission: 'gov.audit.log.search'
  },
  {
    code: 'LOGIN',
    label: '登录日志',
    retention: '5 年',
    scope: '平台审计、本人、租户管理员（自家）',
    permission: 'gov.audit.log.search'
  },
  {
    code: 'API',
    label: '接口调用',
    retention: '180 天（原文加密归档）',
    scope: '平台技术；租户（自家应用）',
    permission: 'gov.audit.log.search'
  },
  {
    code: 'ACCESS',
    label: '访问与鉴权',
    retention: '5 年',
    scope: '平台审计、安全；租户管理员（自家）',
    permission: 'gov.audit.log.search'
  },
  {
    code: 'ROUTE_DECISION',
    label: '路由决策',
    retention: '180 天',
    scope: '平台运营；服务商只见排序结果',
    permission: 'gov.audit.log.search'
  },
  {
    code: 'ACT_AS',
    label: '代为操作',
    retention: '5 年',
    scope: '平台审计；代操作必须可追溯到被代人',
    permission: 'gov.audit.log.search'
  },
  {
    code: 'VIEW_AS',
    label: '视角切换',
    retention: '5 年',
    scope: '平台审计；只读视角切换全程留痕',
    permission: 'gov.audit.log.search'
  },
  {
    code: 'EXPORT',
    label: '导出审计',
    retention: '5 年',
    scope: '平台审计',
    permission: 'gov.audit.log.search'
  },
  {
    code: 'CHANNEL_INTERACTION',
    label: '渠道交互',
    retention: '180 天（原始报文加密归档）',
    scope: '平台技术、渠道运营；租户不可见密钥与成本',
    permission: 'gov.audit.log.channelread'
  },
  {
    code: 'CALLBACK',
    label: '回调记录',
    retention: '180 天（原始报文加密归档）',
    scope: '平台技术、渠道运营；租户（自家）',
    permission: 'gov.audit.log.channelread'
  },
  {
    code: 'QUERY_TRACE',
    label: '查单记录',
    retention: '180 天',
    scope: '平台技术、渠道运营；租户（自家）',
    permission: 'gov.audit.log.channelread'
  },
  {
    code: 'JOB',
    label: '任务执行',
    retention: '5 年',
    scope: '平台运维、审计',
    permission: 'gov.audit.log.search'
  },
  {
    code: 'FUND_OP',
    label: '资金操作',
    retention: '5 年',
    scope: '平台财务、审计；租户（自家）',
    permission: 'gov.audit.log.search'
  }
]

/**
 * 后端 `LogQueryService.LogEntry` 序列化结果。
 *
 * 注意：后端条目不含 `log_type / request_id / detail_json / ip / result 三态`；
 * `result` 目前由服务层固定为 `OK`，`client_ip` 与两条哈希可为 null。
 * 不要把旧字段"补"回来伪造数据——查不到就显示 `—`。
 */
export interface LogRow {
  readonly id: number | string
  readonly log_no: string
  readonly tenant_id: string
  readonly operator: string
  readonly module: string
  readonly action: string
  readonly target_ref: string
  readonly result: string
  readonly trace_id: string
  readonly client_ip: string | null
  readonly occurred_at: string
  readonly prev_hash: string | null
  readonly curr_hash: string | null
  /** §15.6.1 资金类扩展字段；旧类别为 null/undefined。 */
  readonly channel_code?: string | null
  readonly biz_no?: string | null
  readonly amount?: number | null
  readonly cost_ms?: number | null
  readonly channel_status?: string | null
  readonly trigger_type?: string | null
  readonly verify_result?: string | null
  readonly process_result?: string | null
  /** 详情返回脱敏快照；列表通常为 null。 */
  readonly snapshot_json?: string | null
}

/** 与后端 search 方法的 `@RequestParam` 一一对应；category 走路径，不放 query。 */
export interface LogQuery {
  readonly category: LogCategory
  readonly tenant_id?: string
  readonly operator?: string
  readonly module?: string
  readonly action?: string
  readonly keyword?: string
  readonly result?: string
  readonly merchant_no?: string
  readonly service_provider_no?: string
  readonly business_no?: string
  readonly trace_id?: string
  readonly client_ip?: string
  readonly from?: string
  readonly to?: string
  readonly page?: number
  readonly size?: number
}

/** 后端 `PageResult`：没有 `truncated_range`——超 31 天由服务层直接报错。 */
export interface LogPage {
  readonly list: readonly LogRow[]
  readonly total: number
  readonly has_more: boolean
}

/**
 * 生成本地时间串（不含 Z/偏移），供 `from` / `to` 使用。
 * 后端默认时间窗 7 天、单次上限 31 天，超范围会返回"单次最多查询 31 天"。
 */
export function toBackendDateTime(date: Date): string {
  const pad = (value: number): string => String(value).padStart(2, '0')
  return (
    `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}` +
    `T${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
  )
}

/**
 * 检索日志。category 必须 encodeURIComponent：类别来自页签枚举但入口是字符串，
 * 不编码一旦将来出现含特殊字符的类别就会打通到别的路由。
 */
export function fetchLogs(query: LogQuery): Promise<LogPage> {
  const { category, ...rest } = query
  const params: Record<string, string | number> = {}
  for (const [key, value] of Object.entries(rest)) {
    if (value !== undefined && value !== null && value !== '') {
      params[key] = value as string | number
    }
  }
  return http.get<LogPage>(`/v1/admin/logs/${encodeURIComponent(category)}`, params)
}

/** 单条详情（返回脱敏快照；不提供"查看明文"端点，§15.6.2）。 */
export function fetchLogDetail(
  category: LogCategory,
  id: number | string,
  tenantId?: string
): Promise<LogRow> {
  return http.get<LogRow>(`/v1/admin/logs/${encodeURIComponent(category)}/detail`, {
    id,
    tenant_id: tenantId
  })
}

/** 后端 `TraceNode`：节点是模块/动作/对象，不再有前端自造的 step/detail 字段。 */
export interface TraceNode {
  readonly module: string
  readonly action: string
  readonly result: string
  readonly target_ref: string
  readonly occurred_at: string
  readonly elapsed_ms: number
}

/** 后端 `TraceView`。 */
export interface TraceChain {
  readonly trace_id: string
  readonly nodes: readonly TraceNode[]
}

export function fetchTraceChain(traceId: string): Promise<TraceChain> {
  return http.get<TraceChain>(`/v1/admin/logs/trace/${encodeURIComponent(traceId)}`)
}

/**
 * 后端 `ChainCheck`：字段是 `checked_count` / `broken_at_log_no` / `message`，
 * 没有前端以前的 `verified_at`；断链位置是 log_no 而不是数组下标。
 */
export interface ChainVerifyResult {
  readonly tenant_id: string
  readonly checked_count: number
  readonly intact: boolean
  readonly broken_at_log_no: number | null
  readonly message: string
}

export interface ChainVerifyOptions {
  readonly from_log_no?: number
  readonly limit?: number
}

/**
 * 哈希链校验。tenant_id 由调用方从会话上下文传入，页面不得写死，
 * 也不允许为空——后端 `@RequestParam("tenant_id")` 必填。
 */
export function verifyLogChain(
  tenantId: string,
  options: ChainVerifyOptions = {}
): Promise<ChainVerifyResult> {
  if (!tenantId) {
    return Promise.reject(new Error('当前会话缺少租户标识，无法校验哈希链；请使用平台审计账号登录'))
  }
  return http.get<ChainVerifyResult>('/v1/admin/logs/chain/verify', {
    tenant_id: tenantId,
    from_log_no: options.from_log_no,
    limit: options.limit
  })
}

/*
 * 刻意不提供 revealLogPlainText()：后端全库没有 `/v1/admin/logs/reveal`，
 * LogEntry 本身就是脱敏条目（"不含请求体原文"），明文查看在后端只是注释里的约束，
 * 并无可用端点。详情抽屉会对此给出可见说明，而不是放一个点了必 404 的按钮。
 */
