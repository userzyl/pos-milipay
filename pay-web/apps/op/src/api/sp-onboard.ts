import type { TrialConvertRequirements } from '@pos-web/shared'
import { http } from './instance'

export {
  TRIAL_DAYS,
  TRIAL_EXCLUDED,
  TRIAL_REMIND_DAYS,
  canConvertToPaid,
  convertGaps,
  shouldRemindConvert,
  trialRemainingDays
} from '@pos-web/shared'

/**
 * 服务商入驻（需求 §5.1、§5.1.1，P-OP-02 的写操作补全）。
 *
 * 两条路径**前置不同、审核强度不同，不得混用**：
 * | 路径 | 发起方 | 适用 | 前置 | 结果 |
 * |---|---|---|---|---|
 * | A 商务开通 | 平台商务建号 | 有商务跟进的中大型服务商 | 合同、费率确认书、保证金规则三件齐备 | 直接 `ACTIVE` |
 * | B 自助开通 | 服务商自行注册 | 长尾、试用客户 | 主体资料通过初筛即可 | 先 `TRIAL`，签约后转 `ACTIVE` |
 *
 * 一个容易做错的点：**A 路径的"前置三件"不是提示，是硬门**。缺任一件服务商
 * 可登录但**不能代客进件**——"能登录不能干活"是刻意设计：让它先把该签的签完，
 * 而不是先跑起来再补合同。
 */

/** 开通前置三件（A 路径）。缺任一件 → 能登录不能代客进件。 */
export interface OnboardPrerequisites {
  readonly contract_effective: boolean
  readonly rate_confirm_effective: boolean
  readonly deposit_rule_configured: boolean
}

export function prerequisitesPassed(value: OnboardPrerequisites): boolean {
  return value.contract_effective && value.rate_confirm_effective && value.deposit_rule_configured
}

/**
 * 前置缺口的中文清单。
 *
 * 必须逐项列出而不是一句"前置未齐"：商务要知道去催哪一份文件，
 * 合并成一句话会让它反复来问。
 */
export function prerequisiteGaps(value: OnboardPrerequisites): readonly string[] {
  const gaps: string[] = []
  if (!value.contract_effective) gaps.push('合同未生效')
  if (!value.rate_confirm_effective) gaps.push('费率确认书未生效')
  if (!value.deposit_rule_configured) gaps.push('保证金应缴规则未配置')
  return gaps
}

/** A 商务开通：提交企业资质。 */
export interface SpOnboardSubmitPayload {
  readonly sp_name: string
  readonly license_no: string
  readonly legal_name: string
  readonly legal_id_mask: string
  readonly business_scope: string
  readonly bank_account_name: string
  readonly bank_account_mask: string
  readonly bank_name: string
  readonly contact_name: string
  readonly contact_mobile: string
  readonly path: 'A'
}

export interface SpOnboardResult {
  readonly sp_no: string
  readonly tenant_id: string
  readonly sp_name: string
  readonly status: string
  readonly prerequisites: OnboardPrerequisites
  /** 缺前置时给"能做什么、不能做什么"，而不是只给状态。 */
  readonly capability_note: string
}

export function submitSpOnboard(
  payload: SpOnboardSubmitPayload,
  idempotencyKey: string
): Promise<SpOnboardResult> {
  return http.post<SpOnboardResult>('/v1/admin/sp/onboard/submit', payload, { idempotencyKey })
}

/** 平台审核主体真实性 + 经营范围。 */
export function approveSpOnboard(
  payload: { sp_no: string; approved: boolean; comment: string },
  idempotencyKey: string
): Promise<SpOnboardResult> {
  return http.post<SpOnboardResult>('/v1/admin/sp/onboard/review', payload, { idempotencyKey })
}

/** 分配可用渠道与号源（建号后的独立动作）。 */
export function assignSpChannels(
  payload: { sp_no: string; channel_codes: readonly string[]; source_nos: readonly string[] },
  idempotencyKey: string
): Promise<{ sp_no: string; channel_count: number; source_count: number }> {
  return http.post('/v1/admin/sp/onboard/assign', payload, { idempotencyKey })
}

/** 录入前置三件（合同 / 费率确认书 / 保证金规则）。 */
export function saveSpPrerequisites(
  payload: { sp_no: string } & OnboardPrerequisites,
  idempotencyKey: string
): Promise<SpOnboardResult> {
  return http.post<SpOnboardResult>('/v1/admin/sp/onboard/prerequisites', payload, {
    idempotencyKey
  })
}

/** 置启用（最后一步）。前置未齐必须拒绝。 */
export function activateSp(
  spNo: string,
  idempotencyKey: string
): Promise<SpOnboardResult> {
  return http.post<SpOnboardResult>(
    '/v1/admin/sp/onboard/activate',
    { sp_no: spNo },
    { idempotencyKey }
  )
}

// ---------------------------------------------------------------- B 路径：自助试用

/**
 * 试用期规则（需求 §5.1.1）**定义在 `@pos-web/shared/trial`**，此处仅转出。
 *
 * 为什么不在本文件定义：同一组规则服务商端（`apps/sp`）也在用——
 * 「30 天」「到期前 7 天」「转正四项」若两端各写一份，改期时必然只改一边，
 * 转正谈判时双方各拿一个数字。唯一口径在 shared，两端 import 同一份。
 *
 * 语义重温（对外承诺，不是可随手调的展示参数）：
 * - 30 天：统一配置，不得逐户手工改；
 * - **不能收真钱**：只开沙箱与平台测试号源。未签约主体真实收单会产生
 *   "钱到了但没有合同依据"的结算难题——不结则商户投诉，结则等于无合同放款。
 */

export interface TrialStatus {
  readonly tenant_id: string
  readonly sp_no: string
  readonly sp_name: string
  readonly status: string
  readonly started_at: string
  readonly expire_at: string
  readonly remaining_days: number
  readonly sandbox_only: boolean
  readonly merchant_count: number
  readonly merchant_limit: number
  readonly source_count: number
  readonly source_limit: number
  /** 转正四项，缺一不可。 */
  readonly convert_requirements: TrialConvertRequirements
}

/** 自助注册（B 路径，无需登录）。 */
export function submitTrialRegister(
  payload: {
    sp_name: string
    license_no: string
    legal_name: string
    contact_mobile: string
    email: string
    category_scope: string
  },
  idempotencyKey: string
): Promise<TrialStatus> {
  return http.post<TrialStatus>('/v1/sp/onboard/register', payload, { idempotencyKey })
}

export function fetchTrialStatus(): Promise<TrialStatus> {
  return http.get<TrialStatus>('/v1/sp/onboard/trial-status')
}

/** 转正：四项齐备才允许。 */
export function convertTrial(
  idempotencyKey: string
): Promise<{ tenant_id: string; status: string; note: string }> {
  return http.post('/v1/sp/onboard/convert', {}, { idempotencyKey })
}
