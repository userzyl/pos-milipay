import { http } from './instance'

/**
 * 号源新建与迁移换绑（需求 §4.10.2、§4.8，P-OP-18）。
 *
 * 两条不可改的字段：**归属服务商 / 渠道 / 通道商模式**。
 * 变更只能走"迁移换绑"，不允许原地改 `owner_tenant_id`（§4.10.4 分配对象表原文）。
 *
 * 下线不可逆：`OFFLINE` 之后不可再启用，只能新建；历史交易仍按原号源统计。
 * 界面不做"再启用"按钮，也不给它 disabled 态——不存在的动作不该出现在 DOM 里（H4）。
 */

export interface SourceAdminView {
  readonly source_no: string
  readonly source_name: string
  readonly channel_code: string
  readonly channel_name: string
  readonly sp_no: string
  readonly owner_tenant_id: string
  readonly access_mode: string
  readonly status: string
  readonly remain_quota_fen: number
  readonly remain_quota_display: string
  readonly single_limit_fen: number
  readonly single_limit_display: string
  readonly daily_limit_fen: number
  readonly daily_limit_display: string
  readonly success_rate_bp: number
  readonly unknown_count: number
  readonly abnormal_pending: number
  readonly cert_expire_date: string
  readonly cost_version: string
}

/** 号源状态机（§4.10.2 状态流转，顺序即合法推进方向）。 */
export const SOURCE_STATUS_FLOW: readonly string[] = [
  'NOT_EFFECTIVE',
  'EFFECTIVE',
  'WARNING',
  'SUSPENDED',
  'OFFLINE'
]

/** 迁移前必须校验的三件事，逐项显示结果，不合并成一句"不可迁移"。 */
export interface MigrationCheck {
  readonly key: string
  readonly label: string
  readonly passed: boolean
  readonly detail: string
}

export interface SourceCreatePayload {
  readonly sp_no: string
  readonly channel_code: string
  /**
   * 区域标签（需求 §3.7 硬约束②）。
   *
   * 号源唯一性按「服务商 + 渠道 + 区域标签」判定，**没有默认值**：
   * 不同区域的收单主体与税务归属可能不同，替用户猜一个区域等于替他
   * 决定税务归属，这是不能代劳的事。
   */
  readonly region_tag: string
  readonly access_mode: string
  readonly source_name: string
  readonly cost_version: string
  readonly credential_ref: string
}

export interface SourceMigratePayload {
  readonly source_no: string
  readonly target_sp_no: string
  readonly reason: string
}

/** §4.10.2 编辑号源：归属/渠道/通道商模式不在 payload 里（只能迁移）。 */
export interface SourceUpdatePayload {
  readonly source_no: string
  readonly source_name: string
  readonly remark?: string
  readonly cost_version_ref?: string
  readonly credential_ref?: string
  readonly timeout_ms?: number
  readonly retry_times?: number
  readonly close_seconds?: number
}

/** §4.8 迁移单（后端返回；审批前不改归属）。 */
export interface SourceMigrationView {
  readonly migration_no: string
  readonly source_no: string
  readonly channel_code: string
  readonly from_owner_tenant_id: string
  readonly from_sp_no: string | null
  readonly target_sp_no: string
  readonly initiator: string | null
  readonly reason: string
  readonly effective_at: string | null
  readonly affected_order_count: number | null
  readonly status: string
  readonly approver: string | null
  readonly approved_at: string | null
  readonly channel_reapply_status: string
  readonly remark: string | null
}

export function fetchSourceAdminList(): Promise<SourceAdminView[]> {
  return http.get<SourceAdminView[]>('/v1/admin/source/list')
}

/**
 * 新建号源。创建即 `NOT_EFFECTIVE`（§4.10.2 原文）。
 *
 * 适配器未实现的渠道由服务端拒绝并给出原因——前端不重复判定：
 * 渠道是否实现是可变的服务端事实，前端缓存一份就会与真实情况脱节。
 */
export function createSource(
  payload: SourceCreatePayload,
  idempotencyKey: string
): Promise<SourceAdminView> {
  return http.post<SourceAdminView>('/v1/admin/source/create', payload, { idempotencyKey })
}

export function migrateSource(
  payload: SourceMigratePayload,
  idempotencyKey: string
): Promise<SourceMigrationView> {
  return http.post<SourceMigrationView>('/v1/admin/source/migrate', payload, { idempotencyKey })
}

/** §4.8：审批通过后执行归属变更（有在途会被拒绝）。 */
export function approveSourceMigration(
  payload: { readonly migration_no: string; readonly remark?: string },
  idempotencyKey: string
): Promise<SourceMigrationView> {
  return http.post<SourceMigrationView>('/v1/admin/source/migrate/approve', payload, {
    idempotencyKey
  })
}

/** §4.10.2：编辑号源（名称/备注/成本版本/凭证引用/超时/重试/关单时长）。 */
export function updateSource(
  payload: SourceUpdatePayload,
  idempotencyKey: string
): Promise<SourceAdminView> {
  return http.post<SourceAdminView>('/v1/admin/source/update', payload, { idempotencyKey })
}

export function changeSourceStatus(
  payload: { readonly source_no: string; readonly status: string; readonly reason: string },
  idempotencyKey: string
): Promise<SourceAdminView> {
  return http.post<SourceAdminView>('/v1/admin/source/status', payload, { idempotencyKey })
}

/**
 * 迁移前置校验（纯函数，只读入参，不发请求）。
 *
 * 三个检查项分开显示而不合并：运营需要知道"卡在哪一项"。
 * 合并成"不满足迁移条件"等于让用户自己猜。服务端仍做最终判定。
 */
export function buildMigrationChecks(input: {
  readonly source: SourceAdminView | null
  readonly targetSpNo: string
  readonly spOptions: readonly string[]
}): readonly MigrationCheck[] {
  const source = input.source
  return [
    {
      key: 'in_transit',
      label: '在途与未知态已收敛',
      passed: (source?.unknown_count ?? 0) === 0,
      detail:
        (source?.unknown_count ?? 0) === 0
          ? '没有未知态交易，可以迁移'
          : `仍有 ${source?.unknown_count} 笔未知态交易，迁移会把归属切换时点的在途挂到新服务商，须先收敛`
    },
    {
      key: 'target',
      label: '目标服务商已选定且与原归属不同',
      passed: Boolean(input.targetSpNo) && input.spOptions.includes(input.targetSpNo) && input.targetSpNo !== source?.sp_no,
      detail: !input.targetSpNo
        ? '请先选择目标服务商'
        : input.targetSpNo === source?.sp_no
          ? '目标服务商与原归属相同，无需迁移'
          : '目标服务商有效'
    },
    {
      key: 'offline',
      label: '号源未下线',
      passed: source?.status !== 'OFFLINE',
      detail:
        source?.status === 'OFFLINE'
          ? '已下线的号源不可迁移也不可再启用，只能新建号源'
          : '号源处于可迁移状态'
    }
  ]
}
