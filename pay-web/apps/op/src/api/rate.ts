import { http } from './instance'

/**
 * 费率与分润配置中心（需求 §5.7，对应编号 OP-B2）。
 *
 * 四层配置对象（§5.7.1）在界面上是四个页签，但**取数口径各不相同**：
 * - 商户费率：平台可代配，服务商在额度内自助；
 * - 通道成本：**仅平台**，对服务商与商户永久隐藏（§4.1）；
 * - 服务商分润：仅平台按合同配；
 * - 代理分润：服务商在其应得内配，平台可看。
 *
 * 金额/费率一律 `bp`（万分比整数），禁止浮点（§5.7.2）。
 */

/** 费率版本状态（§5.7.2）：草稿 / 审批中 / 待生效 / 生效中 / 已失效 / 已驳回。 */
export type RateVersionStatus =
  | 'DRAFT'
  | 'APPROVING'
  | 'PENDING_EFFECT'
  | 'EFFECTIVE'
  | 'EXPIRED'
  | 'REJECTED'

export interface RateVersion {
  readonly version_no: string
  readonly target_type: 'MERCHANT' | 'CHANNEL_COST' | 'SP_PROFIT'
  readonly target_no: string
  readonly target_name: string
  /** 维度：商户 / 类目 / 渠道 / 场景（商户费率）；号源（成本）；公司（分润）。 */
  readonly dimension: string
  readonly dimension_value: string
  readonly rate_bp: number
  readonly rate_display: string
  readonly status: RateVersionStatus
  /** 依据：费率确认书编号（商户费率必填）/ 合同编号（分润必填）。 */
  readonly basis_no: string
  readonly effective_from: string
  readonly effective_to: string | null
  readonly submitted_by: string
  readonly approved_by: string | null
  readonly executed_by: string | null
  readonly created_at: string
  /** 该对象是否已有待生效版本（§5.7.6：两个待生效版本不允许并存）。 */
  readonly has_pending: boolean
}

/** 商户费率视图：带成本/分润/留存三项，供恒等式校验与界面对账。 */
export interface MerchantRateView {
  readonly mch_no: string
  readonly mch_name: string
  readonly sp_no: string
  readonly sp_name: string
  readonly channel_code: string
  readonly source_no: string
  readonly rate_bp: number
  readonly rate_display: string
  /** 成本：服务商与商户侧不可见，接口按角色裁剪（此处平台视角给全）。 */
  readonly cost_bp: number
  readonly sp_profit_bp: number
  readonly platform_keep_bp: number
  readonly version_no: string
  readonly effective_from: string
  /** 平台给定的自助调价区间，越界直接拒绝，不静默截断（§5.7.5）。 */
  readonly self_min_bp: number
  readonly self_max_bp: number
  /** 该商户可用号源里的最低成本，用于"低于最低成本"判定。 */
  readonly min_cost_bp: number
  /** 是否已有在途（审批中/待生效）版本；有则不允许再提交。 */
  readonly has_pending: boolean
}

export interface SpProfitView {
  readonly sp_no: string
  readonly sp_name: string
  readonly profit_bp: number
  readonly profit_display: string
  readonly version_no: string
  readonly effective_from: string
  readonly contract_no: string
  /** 服务商应得里已分给下级代理的比例。 */
  readonly allocated_bp: number
}

export interface AgentProfitItem {
  readonly agent_no: string
  readonly agent_name: string
  readonly sp_no: string
  readonly level: number
  readonly profit_bp: number
  readonly profit_display: string
  readonly parent_agent_no: string | null
  readonly kind: 'AGENT' | 'PROMOTER'
  /** 推广员不进比率链，单独配置计酬规则（§5.7.4 推广员）。 */
  readonly reward_rule: string | null
}

/**
 * 四类配置对象共用一个列表接口，靠 `scope` 区分。
 *
 * 为什么不做四个接口：注册表（P-OP-23）只登记了 `/v1/admin/rate/list` 一条读口径；
 * 四个对象的结构在"版本"这个维度上是同构的，拆四个接口会让服务端与前端
 * 各维护四套几乎相同的筛选与分页逻辑。`scope` 是**显式必填**，
 * 不给默认值——默认值会让"取错了范围"变成静默错误。
 */
export type RateScope = 'MERCHANT' | 'SP_PROFIT' | 'AGENT_PROFIT' | 'VERSION'

export function fetchRateVersions(params?: {
  target_type?: string
  status?: string
  keyword?: string
}): Promise<RateVersion[]> {
  return http.get<RateVersion[]>('/v1/admin/rate/list', { scope: 'VERSION', ...params })
}

export function fetchMerchantRates(params?: {
  keyword?: string
  sp_no?: string
}): Promise<MerchantRateView[]> {
  return http.get<MerchantRateView[]>('/v1/admin/rate/list', { scope: 'MERCHANT', ...params })
}

export function fetchSpProfits(keyword?: string): Promise<SpProfitView[]> {
  return http.get<SpProfitView[]>('/v1/admin/rate/list', {
    scope: 'SP_PROFIT',
    ...(keyword ? { keyword } : {})
  })
}

export function fetchAgentProfits(spNo?: string): Promise<AgentProfitItem[]> {
  return http.get<AgentProfitItem[]>('/v1/admin/rate/list', {
    scope: 'AGENT_PROFIT',
    ...(spNo ? { sp_no: spNo } : {})
  })
}

/** 第一步：试算（不落库、不产生版本，§5.7.3）。 */
export interface RateTrialPayload {
  readonly target_type: RateVersion['target_type']
  readonly target_no: string
  readonly target_rate_bp: number
}

export interface RateTrialResult {
  readonly holds: boolean
  readonly reason: string
  readonly composed_bp: number
  readonly platform_keep_bp: number
  readonly platform_keep_display: string
  /** 该商户历史月均手续费变化（bp 差），用于判断商户会怎么感受。 */
  readonly monthly_fee_delta_bp: number
  readonly monthly_fee_delta_display: string
  /** 同上，换算成金额展示串；由服务端给，页面不乘除。 */
  readonly monthly_fee_delta_amount_display: string
  /** 受影响订单量（近 30 天）。 */
  readonly affected_order_count: number
  readonly min_cost_bp: number
  readonly min_cost_display: string
}

export function trialRateChange(payload: RateTrialPayload): Promise<RateTrialResult> {
  return http.post<RateTrialResult>('/v1/admin/rate/trial', payload)
}

/** 第二~四步：提交 → 审批 → 生效（五步顺序不可跳，§5.7.3）。 */
export interface RateSubmitPayload {
  readonly target_type: RateVersion['target_type']
  readonly target_no: string
  readonly target_rate_bp: number
  readonly dimension: string
  readonly dimension_value: string
  readonly basis_no: string
  readonly effective_time: 'IMMEDIATE' | 'NEXT_DAY'
  /** 紧急调价须双人确认并记录原因（§5.7.6）。 */
  readonly urgent: boolean
  readonly urgent_reason?: string
}

export interface RateSubmitResult {
  readonly version_no: string
  readonly status: RateVersionStatus
  readonly approval_no: string
  /** 审批通过 ≠ 生效：必须再走一次执行（§5.7.3 第 3/4 步）。 */
  readonly notice: string
}

export function submitRateChange(
  payload: RateSubmitPayload,
  idempotencyKey: string
): Promise<RateSubmitResult> {
  return http.post<RateSubmitResult>('/v1/admin/rate/save', payload, { idempotencyKey })
}

export function effectRateVersion(
  payload: { version_no: string },
  idempotencyKey: string
): Promise<{ version_no: string; status: RateVersionStatus; effective_from: string }> {
  return http.post('/v1/admin/rate/effect', payload, { idempotencyKey })
}

/**
 * 回滚：**不是删除新版本**，而是生成一个把值改回旧值的新版本（§5.7.6）。
 * 接口因此返回一个**新的** version_no，页面要能区分"回滚出的新版本"与"被回滚的旧版本"。
 */
export function rollbackRateVersion(
  payload: { version_no: string; reason: string },
  idempotencyKey: string
): Promise<{ version_no: string; rollback_from: string; status: RateVersionStatus }> {
  return http.post('/v1/admin/rate/rollback', payload, { idempotencyKey })
}

/** §5.7.2 状态机补齐：审批中 → 已驳回（理由必填，版本链保留）。 */
export function rejectRateVersion(
  payload: { version_no: string; reason: string },
  idempotencyKey: string
): Promise<{ version_no: string; status: RateVersionStatus }> {
  return http.post('/v1/admin/rate/reject', payload, { idempotencyKey })
}

/** 批量调价：部分对象校验失败时整单拒绝（§5.7.6）。 */
export interface BatchRatePayload {
  readonly scope: 'SP_ALL' | 'CATEGORY_ALL'
  readonly scope_value: string
  readonly target_rate_bp: number
  readonly basis_no: string
}

export interface BatchRateResult {
  readonly approval_no: string
  readonly total: number
  readonly accepted: number
  /** 整单拒绝时这里非空，且 `accepted` 必须为 0。 */
  readonly rejected: readonly { readonly mch_no: string; readonly reason: string }[]
  readonly all_or_nothing: boolean
}

export function submitBatchRate(
  payload: BatchRatePayload,
  idempotencyKey: string
): Promise<BatchRateResult> {
  return http.post<BatchRateResult>('/v1/admin/rate/batch', payload, { idempotencyKey })
}

/** 保存代理分润链；服务端二次校验（界面校验只是提前拦）。 */
export function saveAgentProfits(
  payload: { sp_no: string; rules: readonly { agent_no: string; profit_bp: number }[] },
  idempotencyKey: string
): Promise<{ saved: boolean; allocated_bp: number; remain_bp: number }> {
  return http.post(
    '/v1/admin/rate/save',
    { scope: 'AGENT_PROFIT', ...payload },
    { idempotencyKey }
  )
}
