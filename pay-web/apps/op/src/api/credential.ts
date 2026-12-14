import { http } from './instance'

/**
 * 授权令牌与证书台账（需求 §4.12，P-OP-21）。
 *
 * 五条硬规则里与本页直接相关的三条：
 * 1. **只写不读**：接口永不返回明文，只给末 4 位 / 到期日 / 状态。
 *    前端"查看"按钮不存在——不是禁用，是不渲染。
 * 2. **平台独占**：服务商、商户的任何响应里物理不存在这些字段。
 * 3. **到期预警**：到期前 30/15/7 天通知；过期未换 → 号源自动 `SUSPENDED`。
 *
 * 因此这里的类型里没有任何 `secret` / `private_key` 字段，
 * 提交时明文只走一次上行（`CredentialSubmitPayload.secret`），不进任何回显路径。
 */

export interface CredentialRow {
  readonly credential_no: string
  readonly credential_type: string
  /** 只能是掩码串（`****` + 末 4 位），服务端已脱敏。 */
  readonly serial_mask: string
  readonly channel_code: string
  readonly channel_name: string
  readonly source_no: string
  readonly expire_date: string
  readonly status: string
  readonly version: number
  readonly active: boolean
  readonly reauth_needed: boolean
}

export const CREDENTIAL_TYPE_LABEL: Readonly<Record<string, string>> = {
  APIV3_KEY: 'APIv3 密钥',
  PLATFORM_CERT: '平台证书',
  APPAUTH_TOKEN: '应用授权令牌',
  MERCHANT_CERT: '商户 API 证书',
  SIGN_CERT: '签名证书'
}

/** 凭证状态字典：`EXPIRING` 必须显式成"即将到期"，不能留给英文码。 */
export const CREDENTIAL_STATUS_LABEL: Readonly<Record<string, string>> = {
  ACTIVE: '生效中',
  EXPIRING: '即将到期',
  EXPIRED: '已过期',
  PENDING_ACTIVATE: '待激活',
  RETIRED: '已退役'
}

/** 预警档位（需求原文 30/15/7 天）。 */
export const CREDENTIAL_WARN_TIERS: readonly number[] = [30, 15, 7]

/**
 * 距到期天数。
 *
 * 这是**展示用的日差**，不是金额计算，允许用毫秒差；但仍按整天向下取整，
 * 避免"还有 0 天"与"已过期 0 天"混在一起（0 天必须显式归入"今天到期"）。
 */
export function daysUntil(expireDate: string, now: Date = new Date()): number | null {
  const target = Date.parse(`${expireDate}T23:59:59+08:00`)
  if (Number.isNaN(target)) return null
  return Math.floor((target - now.getTime()) / 86_400_000)
}

/** 预警档位文案：落进哪一档就说哪一档，不四舍五入到"即将到期"。 */
export function warnTierText(days: number | null): { readonly label: string; readonly tone: 'down' | 'warn' | 'neutral' } {
  if (days === null) return { label: '到期日未知', tone: 'neutral' }
  if (days < 0) return { label: `已过期 ${-days} 天`, tone: 'down' }
  if (days === 0) return { label: '今天到期', tone: 'down' }
  if (days <= 7) return { label: `距到期 ${days} 天（7 天预警）`, tone: 'down' }
  if (days <= 15) return { label: `距到期 ${days} 天（15 天预警）`, tone: 'warn' }
  if (days <= 30) return { label: `距到期 ${days} 天（30 天预警）`, tone: 'warn' }
  return { label: `距到期 ${days} 天`, tone: 'neutral' }
}

export interface CredentialListQuery {
  readonly channel_code?: string
  readonly status?: string
}

export function fetchCredentials(query: CredentialListQuery = {}): Promise<CredentialRow[]> {
  return http.get<CredentialRow[]>('/v1/admin/source/credential/list', { ...query })
}

/** 预警清单：30/15/7 天三档合并返回，页面按档位分组显示。 */
export function fetchExpiringCredentials(): Promise<CredentialRow[]> {
  return http.get<CredentialRow[]>('/v1/admin/source/credential/expiring')
}

export interface CredentialSubmitPayload {
  readonly channel_code: string
  readonly source_no: string
  readonly credential_type: string
  /** 明文只在这一次上行；回包只给末 4 位。 */
  readonly secret: string
}

export interface CredentialSubmitResult {
  readonly credential_no: string
  readonly credential_type: string
  readonly source_no: string
  readonly serial_mask: string
  readonly status: string
  readonly version: number
  readonly notice: string
}

/**
 * 新增 / 轮换凭证。
 *
 * 轮换是一等动作：新凭证 `PENDING_ACTIVATE`、旧凭证保持 `ACTIVE`，
 * 并存 ≥ 7 天后才切流（§4.12.2 第 4 条）。所以这里提交后**不自动激活**，
 * 激活是独立动作、独立权限码。
 */
export function submitCredential(
  payload: CredentialSubmitPayload,
  idempotencyKey: string
): Promise<CredentialSubmitResult> {
  return http.post<CredentialSubmitResult>('/v1/admin/source/credential', payload, {
    idempotencyKey
  })
}

export function activateCredential(
  credentialNo: string,
  idempotencyKey: string
): Promise<CredentialRow> {
  return http.post<CredentialRow>(
    '/v1/admin/source/credential/activate',
    { credential_no: credentialNo },
    { idempotencyKey }
  )
}

/** 凭证明文的最小长度约束（与服务端校验同值，前端只做提前提示）。 */
export const CREDENTIAL_SECRET_MIN_LENGTH = 8
