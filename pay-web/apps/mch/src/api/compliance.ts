import { http } from './instance'

/**
 * 资质台账（P-MC-14，需求 §6.12）。
 *
 * 三条与业务强绑定的规则：
 * 1. **类目↔必备资质联动**：`category_required` 为真的资质缺失或过期，会**限制新增交易**，
 *    而不是等到渠道回执驳回；
 * 2. **到期是硬约束**：`days_left ≤ 0` 即过期，`≤ 30` 进预警；
 * 3. **一证一档**：同一类型每换一次证就是新版本，旧版本不删（审计要看历史）。
 */
export interface MchQualification {
  readonly qual_no: string
  readonly qual_type: string
  readonly qual_name: string
  readonly cert_no: string
  readonly issuer: string
  readonly valid_from: string
  readonly valid_to: string
  readonly annual_check: string
  readonly status: string
  readonly version: number
  readonly file_ref: string
  readonly category_required: boolean
}

/** 资质类型中文名。 */
export const QUAL_TYPE_TEXT: Readonly<Record<string, string>> = {
  BUSINESS_LICENSE: '营业执照',
  FOOD_LICENSE: '食品经营许可证',
  LEGAL_ID: '法人身份证',
  ACCOUNT_PROOF: '对公账户开户证明',
  SPECIAL_PERMIT: '特殊行业许可'
}

/** 年检状态：不是所有资质都要年检，`NOT_REQUIRED` 不能当作"未年检"。 */
export const ANNUAL_CHECK_TEXT: Readonly<Record<string, string>> = {
  PASSED: '已年检',
  PENDING: '待年检',
  OVERDUE: '年检逾期',
  NOT_REQUIRED: '无需年检'
}

/** GET /v1/mch/qualifications（mch.qualification.read）。 */
export function fetchMchQualifications(params?: {
  readonly status?: string
}): Promise<MchQualification[]> {
  return http.get<MchQualification[]>('/v1/mch/qualifications', params)
}

/** 风险处置（P-MC-15，需求 §12.3 四项联动）。 */
export interface MchRiskDisposition {
  readonly disposition_no: string
  readonly disposition_type: string
  readonly risk_level: string
  readonly reason: string
  readonly effective_from: string
  readonly effective_to: string
  readonly operator: string
  readonly status: string
  readonly impact: string
}

/** 处置类型：四项联动里商户端能看到的三项。 */
export const DISPOSITION_TEXT: Readonly<Record<string, { label: string; effect: string }>> = {
  RESTRICT_NEW: { label: '限制新增交易', effect: '不能发起新的收款，已有交易不受影响' },
  LIMIT_HALF: { label: '单笔限额减半', effect: '单笔上限调整为原额度的一半' },
  RELEASE: { label: '解除限制', effect: '恢复原额度与新增能力' },
  FREEZE_SETTLE: { label: '结算冻结', effect: '结算款暂停出账，争议处理完后恢复' }
}

/** GET /v1/mch/risk/dispositions（mch.risk.read）。 */
export function fetchMchRiskDispositions(): Promise<MchRiskDisposition[]> {
  return http.get<MchRiskDisposition[]>('/v1/mch/risk/dispositions')
}
