import { http } from './instance'

/**
 * 任务定义管理（需求 §15.4，P-OP-28）。
 *
 * 这一层严格对齐后端 `JobAdminController` / `JobDefinitionService`：
 * - 列表：GET `/v1/admin/job/definitions`（后端不接收筛选参数，筛选在页面内做）；
 * - 新建/编辑：`/definition/create`、`/definition/edit`，body 用 snake_case Command；
 * - 启停：`/definition/disable`、`/definition/enable` 是两个独立端点，`job_code` 走 query，**没有 status 字段**；
 * - 复制：`/definition/copy` 的 query 是 `source_job_code` + `new_job_code`。
 *
 * 产品纪律仍在，但表达方式改为后端真实字段：
 * - **6 位 cron**（秒 分 时 日 月 周）；5 位会被解析成完全不同的触发时刻；
 * - **分片维度 `dimension` 创建后不可改**——后端 EditCommand 根本没有该字段；后端也没有 `shard_total`，
 *   不再伪造"分片数"字段，改为可读说明；
 * - `exclusive_duty` 非空表示唯一职责，服务端停用时会核验是否还有同职责启用任务；
 * - `financial` 资金类新建/启用/改 cron 都要求双人（提交人 ≠ 确认人）。
 */

/**
 * 后端 `JobDefinitionService.JobDefView`（全局 Jackson SNAKE_CASE 序列化后的字段名）。
 * 下方字段**全部**来自后端，不再混入 `shard_total` / `last_run_*` / `readonly_flags` 等不存在的字段。
 */
export interface JobDefinitionRow {
  readonly job_code: string
  readonly job_name: string
  /** FUND / RECON / TRADE / NOTIFY / ALERT / MAINT */
  readonly category: string
  readonly financial: boolean
  /** CHANNEL / MOD / TENANT / SINGLE；创建后不可改，变更需发版 */
  readonly dimension: string
  readonly cron_expr: string
  /** 秒。后端默认 600 */
  readonly timeout_seconds: number
  readonly retry_times: number
  readonly retry_backoff_seconds: number
  readonly alarm_group: string | null
  readonly handbook_url: string | null
  readonly owner: string | null
  /** ENABLED / DISABLED */
  readonly status: string
  /** 唯一职责标记；非空时服务端停用前会检查是否还有同职责启用任务 */
  readonly exclusive_duty: string | null
  readonly remark: string | null
}

export interface JobQuery {
  readonly keyword?: string
  readonly status?: string
}

/**
 * 后端 `definitions()` 没有 `@RequestParam`：额外参数只供 fixtures 过滤使用，
 * 真实后端会忽略它们，页面同时做本地过滤以保证两种模式下行为一致。
 */
export function fetchJobDefinitionList(query: JobQuery = {}): Promise<JobDefinitionRow[]> {
  return http.get<JobDefinitionRow[]>('/v1/admin/job/definitions', { ...query })
}

/** 后端 `JobDefinitionService.CreateCommand` 的完整 snake_case 形态。 */
export interface JobCreatePayload {
  readonly job_code: string
  readonly job_name: string
  readonly category: string
  readonly financial: boolean
  readonly dimension: string
  readonly cron_expr: string
  readonly timeout_seconds: number
  readonly retry_times: number
  readonly retry_backoff_seconds: number
  readonly alarm_group: string
  readonly handbook_url: string
  readonly owner: string
  readonly remark: string
  /** 后端会用当前登录人覆盖空值；资金类要求 submitter ≠ confirmer */
  readonly submitter: string
  readonly confirmer: string
}

export function createJobDefinition(
  payload: JobCreatePayload,
  idempotencyKey: string
): Promise<JobDefinitionRow> {
  return http.post<JobDefinitionRow>('/v1/admin/job/definition/create', payload, { idempotencyKey })
}

/** 后端 `JobDefinitionService.EditCommand`：白名单字段，dimension 不在其中。 */
export interface JobEditPayload {
  readonly job_code: string
  readonly cron_expr: string
  readonly timeout_seconds: number
  readonly retry_times: number
  readonly retry_backoff_seconds: number
  readonly alarm_group: string
  readonly owner: string
  /** 资金类改 cron 必填的审批单号 */
  readonly op_no: string
  readonly submitter: string
  readonly confirmer: string
}

export function editJobDefinition(
  payload: JobEditPayload,
  idempotencyKey: string
): Promise<JobDefinitionRow> {
  return http.post<JobDefinitionRow>('/v1/admin/job/definition/edit', payload, { idempotencyKey })
}

/** `disable` 的 query：job_code 必填，reason 可选（后端写进 remark）。 */
export interface JobDisableParams {
  readonly reason?: string
}

export function disableJobDefinition(
  jobCode: string,
  idempotencyKey: string,
  params: JobDisableParams = {}
): Promise<JobDefinitionRow> {
  const query = new URLSearchParams({ job_code: jobCode })
  if (params.reason) query.set('reason', params.reason)
  return http.post<JobDefinitionRow>(
    `/v1/admin/job/definition/disable?${query.toString()}`,
    undefined,
    { idempotencyKey }
  )
}

/** `enable` 的 query：job_code 必填；资金类必须给 confirmer（≠ 当前登录人）。 */
export interface JobEnableParams {
  readonly confirmer?: string
}

export function enableJobDefinition(
  jobCode: string,
  idempotencyKey: string,
  params: JobEnableParams = {}
): Promise<JobDefinitionRow> {
  const query = new URLSearchParams({ job_code: jobCode })
  if (params.confirmer) query.set('confirmer', params.confirmer)
  return http.post<JobDefinitionRow>(
    `/v1/admin/job/definition/enable?${query.toString()}`,
    undefined,
    { idempotencyKey }
  )
}

export interface JobCopyParams {
  readonly new_job_name?: string
}

export function copyJobDefinition(
  sourceJobCode: string,
  newJobCode: string,
  idempotencyKey: string,
  params: JobCopyParams = {}
): Promise<JobDefinitionRow> {
  const query = new URLSearchParams({
    source_job_code: sourceJobCode,
    new_job_code: newJobCode
  })
  if (params.new_job_name) query.set('new_job_name', params.new_job_name)
  return http.post<JobDefinitionRow>(
    `/v1/admin/job/definition/copy?${query.toString()}`,
    undefined,
    { idempotencyKey }
  )
}

/* ---------------------------------------------------------------- 执行（§15.4.3） */

/**
 * 触发一次任务执行：`POST /v1/admin/job/execute`。
 *
 * 后端 `ExecuteRequest` record 为 `{jobCode, shardNo}`，全局 Jackson SNAKE_CASE，
 * 因此请求体键是 `job_code` / `shard_no`。返回 `JobRecordVo`（含 jobNo/status/costMs 等）。
 *
 * 注意：后端另有 start/finish/rerun 写端点，但**没有执行记录列表 GET**，
 * 所以前端只能提供"从定义触发执行"，不做执行实例看板（L3515 不建残缺页）。
 */
export interface JobExecutePayload {
  readonly job_code: string
  readonly shard_no: number | null
}

export interface JobRecordView {
  readonly job_no: string
  readonly job_code: string
  readonly shard_no: number | null
  readonly status: string
  readonly started_at: string | null
  readonly finished_at: string | null
  readonly cost_ms: number | null
  readonly total_cnt: number | null
  readonly fail_cnt: number | null
  readonly trace_id: string | null
}

export function executeJobDefinition(
  payload: JobExecutePayload,
  idempotencyKey: string
): Promise<JobRecordView> {
  return http.post<JobRecordView>('/v1/admin/job/execute', payload, { idempotencyKey })
}

/* ---------------------------------------------------------------- 校验与字典 */

/** 后端 `CATEGORIES`：FUND / RECON / TRADE / NOTIFY / ALERT / MAINT。 */
export const CATEGORY_OPTIONS: readonly { readonly value: string; readonly label: string }[] = [
  { value: 'FUND', label: '资金与补偿' },
  { value: 'RECON', label: '对账' },
  { value: 'TRADE', label: '交易' },
  { value: 'NOTIFY', label: '通知' },
  { value: 'ALERT', label: '告警' },
  { value: 'MAINT', label: '运维 / 归档' }
]

/** 后端 `DIMENSIONS`：CHANNEL / MOD / TENANT / SINGLE。 */
export const DIMENSION_OPTIONS: readonly { readonly value: string; readonly label: string }[] = [
  { value: 'CHANNEL', label: '渠道' },
  { value: 'MOD', label: '商户' },
  { value: 'TENANT', label: '租户' },
  { value: 'SINGLE', label: '单例' }
]

export const CATEGORY_LABEL: Readonly<Record<string, string>> = Object.fromEntries(
  CATEGORY_OPTIONS.map((item) => [item.value, item.label])
)

export const DIMENSION_LABEL: Readonly<Record<string, string>> = Object.fromEntries(
  DIMENSION_OPTIONS.map((item) => [item.value, item.label])
)

export const JOB_STATUS_LABEL: Readonly<Record<string, string>> = {
  ENABLED: '已启用',
  DISABLED: '已停用'
}

export interface CronCheck {
  readonly ok: boolean
  readonly fields: number
  readonly reason: string
}

/**
 * 6 位 cron 校验（秒 分 时 日 月 周）。
 *
 * 后端 `validateCron` 也会检查位数（6 或 7），但需求纪律是 6 位；
 * 这里只判位数与字段形态，不判表达式语义，服务端仍做最终校验。
 */
export function checkCron(expression: string): CronCheck {
  const fields = expression.trim().split(/\s+/).filter(Boolean)
  if (fields.length === 0) return { ok: false, fields: 0, reason: 'cron 必填' }
  if (fields.length === 5) {
    return {
      ok: false,
      fields: 5,
      reason: '这是 5 位 cron（分 时 日 月 周），本系统要求 6 位（秒 分 时 日 月 周），请在最前面补秒位'
    }
  }
  if (fields.length !== 6) {
    return {
      ok: false,
      fields: fields.length,
      reason: `cron 必须为 6 位（秒 分 时 日 月 周），当前 ${fields.length} 位`
    }
  }
  const invalid = fields.filter((field) => !/^[\d*/?,\-LW#]+$/i.test(field))
  if (invalid.length > 0) {
    return { ok: false, fields: 6, reason: `以下字段含非法字符：${invalid.join('、')}` }
  }
  return { ok: true, fields: 6, reason: '6 位 cron 格式正确' }
}

/**
 * 由后端 JobDefView 字段派生的展示约束——**不是后端返回的字段**，不要发给后端。
 *
 * - `EXCLUSIVE_DUTY` ← `exclusive_duty` 非空：服务端停用时会检查同职责是否仍有启用任务；
 * - `DUAL_PERSON` ← `financial === true`：新建/启用/改 cron 需要提交人 ≠ 确认人。
 *
 * 分片维度锁定对所有任务成立（EditCommand 无 dimension），属于页面静态说明，不做逐行假字段。
 */
export function jobConstraints(row: JobDefinitionRow): readonly string[] {
  const flags: string[] = []
  if (row.exclusive_duty && row.exclusive_duty.trim()) flags.push('EXCLUSIVE_DUTY')
  if (row.financial) flags.push('DUAL_PERSON')
  return flags
}

/** 派生约束 → 中文原因；页面据此决定"渲染并解释"还是"不渲染"。 */
export function flagReason(flag: string): string {
  switch (flag) {
    case 'EXCLUSIVE_DUTY':
      return '唯一职责任务：若没有其他同职责的任务处于启用状态，服务端将拒绝停用'
    case 'DUAL_PERSON':
      return '资金类任务：新建 / 启用 / 改 cron 必须双人确认（提交人 ≠ 确认人），改 cron 还需审批单号'
    default:
      return flag
  }
}

/** 停用可行性：只有服务端能最终判定；这里仅给出"会核验"的软提示，不做硬拦截。 */
export function disableNote(row: JobDefinitionRow): string {
  return row.exclusive_duty
    ? `该任务标记了唯一职责「${row.exclusive_duty}」：若当前没有其他同职责任务在启用，服务端会拒绝停用。`
    : '停用不改历史执行记录；服务端会校验该任务是否唯一承担某项职责。'
}
