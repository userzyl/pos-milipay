import { http } from './instance'

/**
 * 审批「通过 ≠ 执行」两步分离（需求 §3.11、§15.3，F-12）。
 *
 * 为什么必须两步：审批人判断"该不该做"，执行人判断"现在能不能做"。
 * 合成一步时，审批通过就等于对象已变更——一旦目标对象在此期间失效
 * （费率版本被别人改过、退款单已关闭、限额对象已删除），审批记录与
 * 实际状态就永久不一致，且没有任何机会拦下来。
 *
 * 状态机（本端只负责前两段）：
 * ```
 * PENDING ──decide(APPROVE)──→ APPROVED ──下游业务执行──→ EXECUTED
 *    └────decide(REJECT)────→ REJECTED
 * ```
 * **`APPROVED` 期间被审对象完全不变**——这是这一整套设计的全部意义。
 *
 * 契约边界（实测后端）：
 * - GET `/v1/admin/govern/approvals` / POST `/approvals/decide` 存在；
 * - **没有** `/approvals/execute`（后端只有 decide 与 escalate），
 *   因此本端不发起执行请求，界面也不渲染执行按钮；
 * - 角色只有 GET `/v1/admin/govern/roles`，create/update/delete 均无。
 */
export type ApprovalStatus =
  | 'PENDING'
  | 'APPROVED'
  | 'REJECTED'
  | 'EXECUTED'
  | 'EXECUTE_FAILED'

export const APPROVAL_STATUS_LABEL: Readonly<Record<ApprovalStatus, string>> = {
  PENDING: '待审批',
  APPROVED: '已通过·待执行',
  REJECTED: '已驳回',
  EXECUTED: '已执行',
  EXECUTE_FAILED: '执行失败'
}

export type ApprovalTargetType = 'RATE' | 'LIMIT' | 'REFUND' | 'DISABLE' | 'PRICE'

export interface ApprovalRecord {
  readonly approval_no: string
  readonly target_type: ApprovalTargetType
  readonly target_no: string
  readonly target_name: string
  readonly status: ApprovalStatus
  readonly applicant: string
  readonly decided_by: string | null
  readonly decided_at: string | null
  readonly executed_by: string | null
  readonly executed_at: string | null
  readonly change_summary: string
  /** 执行失败的原因（含 request_id），供下游重试判断。 */
  readonly execute_error: string | null
  readonly created_at: string
}

/**
 * 单据是否仍停在「已通过·待执行」。
 *
 * 这条判定现在只用于**提示与计数**（提醒操作者单据尚未生效），
 * 不再用于渲染执行按钮——后端没有执行接口，按钮点了只会得到 404。
 */
export function canExecute(row: ApprovalRecord): boolean {
  return row.status === 'APPROVED' || row.status === 'EXECUTE_FAILED'
}

/** 待执行说明：必须说清"没生效"以及"由谁执行"，不能让人以为已经做完。 */
export function executeHint(row: ApprovalRecord): string {
  switch (row.status) {
    case 'APPROVED':
      return '审批已通过，目标对象尚未变更。执行由下游业务系统完成，本页不提供执行入口。'
    case 'EXECUTE_FAILED':
      return `上次执行失败：${row.execute_error ?? '未记录原因'}。需由下游系统修正后重试（复用幂等键，不会重复生效），本页不提供执行入口。`
    case 'PENDING':
      return '尚未审批，不能执行。'
    case 'REJECTED':
      return '已驳回，不能执行。'
    case 'EXECUTED':
      return '已执行完成，无需重复执行。'
  }
}

/**
 * 执行结果：后端 `ApprovalService.markExecuted` 的回写结果。
 *
 * 本端**不调用**执行接口，保留类型仅供结果卡展示下游回传的核对信息；
 * 若下游把结果接回来，可直接复用该卡片的 before → after 展示。
 */
export interface ExecuteResult {
  readonly approval_no: string
  readonly status: ApprovalStatus
  readonly target_type?: ApprovalTargetType
  readonly target_no?: string
  readonly before?: string
  readonly after?: string
  readonly executed_by?: string
  readonly executed_at?: string
  readonly note?: string
  readonly execute_error?: string
}

/* ------------------------------------------------------------------ *
 * 响应适配：后端 Map / VO 的键名与页面视图模型不同，统一在 API 层转换。
 * 页面只认 account_no / approval_no 这一套，避免把两套键名扩散到组件里。
 * ------------------------------------------------------------------ */
type RawRow = Record<string, unknown>

function asRaw(value: unknown): RawRow {
  return value !== null && typeof value === 'object' ? (value as RawRow) : {}
}

function pick(source: RawRow, ...keys: readonly string[]): unknown {
  for (const key of keys) {
    const value = source[key]
    if (value !== undefined && value !== null && value !== '') return value
  }
  return undefined
}

function text(value: unknown, fallback = ''): string {
  if (typeof value === 'string') return value
  if (typeof value === 'number' || typeof value === 'boolean') return String(value)
  return fallback
}

function count(value: unknown): number {
  const parsed = typeof value === 'number' ? value : Number(value)
  return Number.isFinite(parsed) ? parsed : 0
}

function flag(value: unknown): boolean {
  return value === true || value === 1 || value === 'true'
}

function approvalStatus(value: unknown): ApprovalStatus {
  const raw = text(value, 'PENDING')
  // fixtures 的 APPROVED_PENDING_EXEC 与后端 APPROVED 是同一语义。
  if (raw === 'APPROVED_PENDING_EXEC') return 'APPROVED'
  const known: readonly ApprovalStatus[] = [
    'PENDING',
    'APPROVED',
    'REJECTED',
    'EXECUTED',
    'EXECUTE_FAILED'
  ]
  return known.includes(raw as ApprovalStatus) ? (raw as ApprovalStatus) : 'PENDING'
}

/** 后端 `Result<List<ApprovalOrderVo>>` → 页面审批视图模型。 */
export function toApprovalRecord(value: unknown): ApprovalRecord {
  const row = asRaw(value)
  const target = pick(row, 'target_type', 'biz_type', 'bizType', 'targetType')
  const decidedBy = pick(row, 'decided_by', 'decidedBy')
  const decidedAt = pick(row, 'decided_at', 'decidedAt', 'finished_at', 'finishedAt')
  const executedBy = pick(row, 'executed_by', 'executedBy')
  const executedAt = pick(row, 'executed_at', 'executedAt')
  const error = pick(row, 'execute_error', 'executeError')
  return {
    approval_no: text(pick(row, 'approval_no', 'approvalNo')),
    target_type: (text(target, 'RATE') as ApprovalTargetType) || 'RATE',
    target_no: text(pick(row, 'target_no', 'ref_no', 'refNo', 'targetNo')),
    target_name: text(pick(row, 'target_name', 'title', 'targetName')),
    status: approvalStatus(pick(row, 'status')),
    applicant: text(pick(row, 'applicant', 'submitter')),
    decided_by: decidedBy == null ? null : text(decidedBy),
    decided_at: decidedAt == null ? null : text(decidedAt),
    executed_by: executedBy == null ? null : text(executedBy),
    executed_at: executedAt == null ? null : text(executedAt),
    change_summary: text(pick(row, 'change_summary', 'changeSummary', 'summary')),
    execute_error: error == null ? null : text(error),
    created_at: text(pick(row, 'created_at', 'createdAt', 'submitted_at', 'submittedAt'))
  }
}

/** `GET /v1/admin/govern/approvals` —— 后端真实路径，去掉旧的 `/approvals/records`。 */
export function fetchApprovalRecords(status?: string): Promise<ApprovalRecord[]> {
  return http
    .get<unknown>('/v1/admin/govern/approvals', { status: status || undefined })
    .then((data) => {
      const list = Array.isArray(data) ? data : (asRaw(data)['list'] ?? [])
      return (Array.isArray(list) ? list : []).map(toApprovalRecord)
    })
}

// ---------------------------------------------------------------- 账号与角色 CRUD

export interface AccountRow {
  readonly account_no: string
  readonly login_name: string
  readonly real_name: string
  readonly mobile_mask: string
  readonly subject_name: string
  readonly subject_no: string
  readonly role_code: string
  readonly data_scope: string
  readonly status: string
  readonly created_at: string
}

export interface AccountCreatePayload {
  readonly login_name: string
  readonly real_name: string
  readonly mobile: string
  readonly subject_no: string
  readonly role_code: string
  readonly data_scope: string
}

/**
 * 账号数据域必须落在操作者的权限范围内。
 *
 * 服务商管理员只能建本域内账号——这是"越权"最容易被忽视的一条：
 * 一个服务商给自己建一个 `PLATFORM` 数据域的账号，就等于自升平台管理员。
 */
export function scopeWithin(operatorScope: string, targetScope: string): boolean {
  const order = ['PLATFORM', 'SERVICE_PROVIDER', 'MERCHANT', 'DIRECT_MERCHANT']
  const operator = order.indexOf(operatorScope)
  const target = order.indexOf(targetScope)
  if (operator < 0 || target < 0) return false
  // 平台可建所有域；其余只能建本域。
  return operatorScope === 'PLATFORM' ? true : target === operator
}

/**
 * 后端 `CreateVo` 不回明文密码（由短信通道下发）。
 * `initial_password` 只在离线 fixtures 里出现，界面据此决定显示一次性密码卡还是下发提示。
 */
export interface AccountCreateResult {
  readonly account_no: string
  readonly initial_password?: string
  readonly note: string
}

/** 后端 `ResetPasswordVo` 同理：只回 `delivered`，明文不进响应体。 */
export interface AccountResetResult {
  readonly account_no: string
  readonly new_password?: string
  readonly note: string
}

export function createAccount(
  payload: AccountCreatePayload,
  idempotencyKey: string
): Promise<AccountCreateResult> {
  return http.post('/v1/admin/govern/accounts/create', payload, { idempotencyKey })
}

/**
 * 修改账号：后端真实路径是 `/accounts/edit`（不是 `/accounts/update`）。
 *
 * 请求体字段名仍有缺口：后端 `EditRequest` 收 `user_no / new_login_name /
 * new_owner_type / new_mobile_*`，没有姓名与角色字段；页面当前沿用 fixtures 口径，
 * 缺口已登记给主理人，不在这里伪造后端不存在的字段。
 */
export function updateAccount(
  payload: { account_no: string; real_name?: string; mobile?: string; role_code?: string },
  idempotencyKey: string
): Promise<{ account_no: string; note: string }> {
  return http.post('/v1/admin/govern/accounts/edit', payload, { idempotencyKey })
}

export function disableAccount(
  payload: { account_no: string; reason: string },
  idempotencyKey: string
): Promise<{ account_no: string; status: string; note: string }> {
  return http.post('/v1/admin/govern/accounts/disable', payload, { idempotencyKey })
}

/** 新密码**可能只返回一次**（离线 fixtures）：接口不提供查询，后端生产环境改为短信下发。 */
export function resetAccountPassword(
  accountNo: string,
  idempotencyKey: string
): Promise<AccountResetResult> {
  return http.post(
    '/v1/admin/govern/accounts/reset-password',
    { account_no: accountNo },
    { idempotencyKey }
  )
}

/** 交接：把名下资源转给另一个账号，原账号随即停用。 */
export function handoverAccount(
  payload: { from_account_no: string; to_account_no: string; reason: string },
  idempotencyKey: string
): Promise<{ from_account_no: string; to_account_no: string; note: string }> {
  return http.post('/v1/admin/govern/accounts/handover', payload, { idempotencyKey })
}

export interface RoleRow {
  readonly role_code: string
  readonly role_name: string
  readonly data_scope: string
  readonly permission_count: number
  readonly builtin: boolean
  readonly account_count: number
  readonly status: string
}

/** 后端 `Result<PageResult<Map>>` → 页面账号视图模型（兼容 fixtures 直接给数组）。 */
export function toAccountRow(value: unknown): AccountRow {
  const row = asRaw(value)
  const roles = pick(row, 'role_code', 'roleCode', 'roles')
  const subjectNo = text(pick(row, 'subject_no', 'subjectNo', 'tenant_id', 'tenantId', 'owner_no'))
  return {
    account_no: text(pick(row, 'account_no', 'user_no', 'userNo')),
    login_name: text(pick(row, 'login_name', 'loginName')),
    real_name: text(pick(row, 'real_name', 'realName', 'displayName')),
    mobile_mask: text(pick(row, 'mobile_mask', 'mobileMask')),
    subject_name: text(
      pick(row, 'subject_name', 'subjectName', 'tenant_name', 'tenantName'),
      subjectNo
    ),
    subject_no: subjectNo,
    role_code: Array.isArray(roles) ? roles.map((item) => text(item)).join(',') : text(roles),
    data_scope: text(pick(row, 'data_scope', 'dataScope', 'owner_type', 'ownerType'), 'PLATFORM'),
    status: text(pick(row, 'status'), 'ACTIVE'),
    created_at: text(pick(row, 'created_at', 'createdAt'))
  }
}

/** `GET /v1/admin/govern/accounts` —— 后端真实路径，去掉旧的 `/accounts/list`。 */
export function fetchAccountRows(): Promise<AccountRow[]> {
  return http
    .get<unknown>('/v1/admin/govern/accounts', { page: 1, page_size: 200 })
    .then((data) => {
      const list = Array.isArray(data) ? data : (asRaw(data)['list'] ?? [])
      return (Array.isArray(list) ? list : []).map(toAccountRow)
    })
}

/** 后端 `Result<List<Map>>` → 页面角色视图模型。 */
export function toRoleRow(value: unknown): RoleRow {
  const row = asRaw(value)
  return {
    role_code: text(pick(row, 'role_code', 'roleCode')),
    role_name: text(pick(row, 'role_name', 'roleName')),
    data_scope: text(pick(row, 'data_scope', 'dataScope', 'tenant_id', 'tenantId'), 'PLATFORM'),
    permission_count: count(pick(row, 'permission_count', 'permissionCount')),
    builtin: flag(pick(row, 'builtin', 'builtIn')),
    account_count: count(pick(row, 'account_count', 'accountCount')),
    status: text(pick(row, 'status'), 'ACTIVE')
  }
}

/** `GET /v1/admin/govern/roles` —— 后端真实路径，去掉旧的 `/roles/list`。 */
export function fetchRoleRows(): Promise<RoleRow[]> {
  return http.get<unknown>('/v1/admin/govern/roles').then((data) => {
    const list = Array.isArray(data) ? data : (asRaw(data)['list'] ?? [])
    return (Array.isArray(list) ? list : []).map(toRoleRow)
  })
}

/**
 * 内置角色不可改权限。
 *
 * 内置角色被改的后果是"某个岗位突然多了一项能力"，而审计里只显示
 * "角色权限变更"，看不出是谁为了什么改的——内置角色因此必须锁定。
 */
export function roleEditable(role: RoleRow): { editable: boolean; reason: string } {
  if (role.builtin) {
    return {
      editable: false,
      reason: '内置角色不可修改权限：内置角色的权限集是岗位职责的一部分，改动会让既有账号静默获得新能力'
    }
  }
  return { editable: true, reason: '' }
}

/**
 * 角色写能力：§3.9 租户自建角色（白名单 + 管理员子集 + 不可删除只停用）。
 *
 * 写操作必须带角色版本：改权限生成新版本并留痕（改前/改后/改动人/影响账号数）。
 */
export interface RoleCreatePayload {
  readonly role_code: string
  readonly role_name: string
  readonly remark?: string
  readonly perm_codes: readonly string[]
  readonly tenant_id?: string
}

export interface RoleVersionRow {
  readonly version_no: number
  readonly perm_codes: readonly string[]
  readonly before: readonly string[]
  readonly after: readonly string[]
  readonly operator: string
  readonly affected_accounts: number
  readonly created_at: string
}



function parseCodes(value: unknown): readonly string[] {
  if (Array.isArray(value)) return value.map((item) => text(item))
  if (typeof value === 'string') {
    try {
      const parsed = JSON.parse(value) as unknown
      return Array.isArray(parsed) ? parsed.map((item) => text(item)) : []
    } catch {
      return []
    }
  }
  return []
}

export function toRoleVersion(value: unknown): RoleVersionRow {
  const row = asRaw(value)
  return {
    version_no: count(pick(row, 'versionNo', 'version_no')),
    perm_codes: parseCodes(pick(row, 'permCodesJson', 'perm_codes')),
    before: parseCodes(pick(row, 'beforeJson', 'before')),
    after: parseCodes(pick(row, 'afterJson', 'after')),
    operator: text(pick(row, 'operator')),
    affected_accounts: count(pick(row, 'affectedAccounts', 'affected_accounts')),
    created_at: text(pick(row, 'createdAt', 'created_at'))
  }
}

export function fetchPublishedPermissions(): Promise<string[]> {
  return http.get<unknown>('/v1/admin/govern/roles/permissions').then((data) => {
    const list = Array.isArray(data) ? data : []
    return list.map((item) => text(item))
  })
}

export function fetchRoleVersions(roleCode: string, tenantId?: string): Promise<RoleVersionRow[]> {
  return http
    .get<unknown>('/v1/admin/govern/roles/versions', {
      tenant_id: tenantId,
      role_code: roleCode
    })
    .then((data) => {
      const list = Array.isArray(data) ? data : (asRaw(data)['list'] ?? [])
      return (Array.isArray(list) ? list : []).map(toRoleVersion)
    })
}

export function createRole(
  payload: RoleCreatePayload,
  idempotencyKey: string
): Promise<GovernRoleResult> {
  return http.post('/v1/admin/govern/roles/create', payload, { idempotencyKey })
}

export function updateRole(
  payload: RoleCreatePayload,
  idempotencyKey: string
): Promise<GovernRoleResult> {
  return http.post('/v1/admin/govern/roles/update', payload, { idempotencyKey })
}

export function disableRole(roleCode: string, idempotencyKey: string): Promise<GovernRoleResult> {
  return http.post('/v1/admin/govern/roles/disable', { role_code: roleCode }, { idempotencyKey })
}

export function enableRole(roleCode: string, idempotencyKey: string): Promise<GovernRoleResult> {
  return http.post('/v1/admin/govern/roles/enable', { role_code: roleCode }, { idempotencyKey })
}

export interface GovernRoleResult {
  readonly role_code: string
  readonly status?: string
  readonly note?: string
}

/** §3.11.3 批量停用：需二次确认并展示影响账号数（由页面负责确认）。 */
export function batchDisableAccounts(
  accountNos: readonly string[],
  reason: string,
  idempotencyKey: string
): Promise<{ requested: number; affected: number }> {
  return http.post('/v1/admin/govern/accounts/batch-disable', {
    account_nos: accountNos,
    reason
  }, { idempotencyKey })
}

/** §3.11.3 批量改角色（仅同主体内）。 */
export function batchChangeAccountRoles(
  accountNos: readonly string[],
  roleCode: string,
  idempotencyKey: string
): Promise<{ requested: number; affected: number; role_code: string }> {
  return http.post('/v1/admin/govern/accounts/batch-roles', {
    account_nos: accountNos,
    role_code: roleCode
  }, { idempotencyKey })
}

/** 账号导出：≤5000 行同步 CSV；导出行为由后端写审计。 */
export function accountExportUrl(params: Record<string, string | number | undefined>): string {
  const query = Object.entries(params)
    .filter(([, value]) => value !== undefined && value !== '')
    .map(([key, value]) => `${encodeURIComponent(key)}=${encodeURIComponent(String(value))}`)
    .join('&')
  return `/v1/admin/govern/accounts/export${query ? `?${query}` : ''}`
}

/**
 * 角色写能力缺口已关闭：后端提供 create/update/disable/enable/versions。
 * 保留常量仅供历史页面引用，新页面请直接使用上方函数。
 */
export const ROLE_WRITE_GAP = ''
