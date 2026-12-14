import type { TrialConvertRequirements } from '@pos-web/shared'
import { http } from './instance'

/**
 * 服务商端 · 自助开通与试用（需求 §5.1.1，P-SP 自助路径）。
 *
 * 与 `apps/op/src/api/sp-onboard.ts` 的关系：**接口路径与字段完全一致**，
 * 但四端各自独立构建、共享包不带业务 URL（F10 §2.2），因此这里独立声明一次。
 * 规则本身（30 天 / 到期前 7 天 / 转正四项）不在这里重定义，
 * 一律从 `@pos-web/shared` 取，避免两端各写一份导致口径漂移。
 */

export {
  TRIAL_DAYS,
  TRIAL_EXCLUDED,
  TRIAL_REMIND_DAYS,
  canConvertToPaid,
  convertGaps,
  shouldRemindConvert,
  trialRemainingDays
} from '@pos-web/shared'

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
  readonly convert_requirements: TrialConvertRequirements
}

export interface TrialRegisterPayload {
  readonly sp_name: string
  readonly license_no: string
  readonly legal_name: string
  readonly contact_mobile: string
  readonly email: string
  readonly category_scope: string
}

/**
 * 自助注册（**无需登录**）。
 *
 * 幂等键必带：用户在网络慢时连点两次，会产生两条 TRIAL 主体，
 * 而查重规则是"同一信用代码直接拒绝"，第二次会看到"该主体已注册"——
 * 用户会以为被别人抢先注册了。幂等键让同一份提交只落地一次。
 */
export function submitTrialRegister(
  payload: TrialRegisterPayload,
  idempotencyKey: string
): Promise<TrialStatus> {
  return http.post<TrialStatus>('/v1/sp/onboard/register', payload, { idempotencyKey })
}

export function fetchTrialStatus(): Promise<TrialStatus> {
  return http.get<TrialStatus>('/v1/sp/onboard/trial-status')
}

/** 转正：四项齐备才允许（服务端同样会拒）。 */
export function convertTrial(
  idempotencyKey: string
): Promise<{ tenant_id: string; status: string; note: string }> {
  return http.post('/v1/sp/onboard/convert', {}, { idempotencyKey })
}
