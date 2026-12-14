import { http } from './instance'

/**
 * 商户资质台账（需求 §6.12，P-OP-25）。
 *
 * 资质不是"进件时传一次"的附件，而是**有有效期、有版本、会过期、会影响可交易能力**的台账。
 * 本节要防的是"证照过期仍在收款"。
 *
 * 四条落在界面上的硬规则：
 * 1. 到期前 30/15/7 天预警；**过期后只限制新增交易**，退款/查询/对账/结算不受影响；
 * 2. 换证生成新版本，旧版留档可回溯（`RETIRED`），不做原地覆盖；
 * 3. **类目 ↔ 必备资质联动**：缺件时类目不可开通，已开通的类目在资质过期后自动关闭；
 * 4. 证号/名称/法人必须与 KYC 一致，不一致拒绝提交并指出冲突字段。
 */

export interface QualificationRow {
  readonly qual_no: string
  readonly mch_no: string
  readonly mch_name: string
  readonly qual_type: string
  readonly qual_name: string
  readonly cert_no: string
  readonly issuer: string
  readonly valid_from: string
  readonly valid_to: string
  readonly annual_check: string
  readonly status: string
  readonly version: number
  readonly category_required: boolean
}

export interface QualificationQuery {
  readonly status?: string
  readonly keyword?: string
}

export function fetchQualifications(query: QualificationQuery = {}): Promise<QualificationRow[]> {
  return http.get<QualificationRow[]>('/v1/admin/qualifications/list', { ...query })
}

export interface QualificationSubmitPayload {
  readonly mch_no: string
  readonly qual_type: string
  readonly cert_no: string
  readonly issuer: string
  readonly valid_from: string
  readonly valid_to: string
  readonly qual_name: string
  /** 扫描件对象存储引用：材料必填，缺件服务端拒绝（§6.12.1）。 */
  readonly media_ref: string
  readonly annual_check?: string
}

export function submitQualification(
  payload: QualificationSubmitPayload,
  idempotencyKey: string
): Promise<{ readonly qual_no: string; readonly status: string }> {
  return http.post('/v1/admin/qualifications/submit', payload, { idempotencyKey })
}

export function approveQualification(
  qualNo: string,
  idempotencyKey: string
): Promise<QualificationRow> {
  return http.post<QualificationRow>(
    '/v1/admin/qualifications/approve',
    { qual_no: qualNo },
    { idempotencyKey }
  )
}

export function rejectQualification(
  qualNo: string,
  reason: string,
  idempotencyKey: string
): Promise<{ readonly qual_no: string; readonly status: string }> {
  return http.post(
    '/v1/admin/qualifications/reject',
    { qual_no: qualNo, reason },
    { idempotencyKey }
  )
}

/** 类目 ↔ 必备资质服务端闸门（缺件/过期拒绝开通，前端不可跳过）。 */
export interface CategoryGateServerRow {
  readonly category_code: string
  readonly category_name: string
  readonly openable: boolean
  readonly missing: readonly string[]
  readonly expired: readonly string[]
}

export function fetchCategoryGates(params: {
  readonly tenant_id?: string
  readonly mch_no: string
}): Promise<CategoryGateServerRow[]> {
  return http.get<CategoryGateServerRow[]>('/v1/admin/qualifications/category-gates', params)
}

/* ---------------------------------------------------------------- 类型与联动 */

export interface QualificationTypeMeta {
  readonly code: string
  readonly label: string
  /** `required` 必备；`category` 类目必备；`channel` 视渠道。 */
  readonly necessity: 'required' | 'category' | 'channel'
  /** 过期后果，直接来自 §6.12.2 表格。 */
  readonly expiredEffect: string
}

export const QUALIFICATION_TYPES: readonly QualificationTypeMeta[] = [
  {
    code: 'BUSINESS_LICENSE',
    label: '营业执照',
    necessity: 'required',
    expiredEffect: '禁止新增交易（退款、查询、对账、结算不受影响）'
  },
  {
    code: 'LEGAL_ID',
    label: '法人身份证',
    necessity: 'required',
    expiredEffect: '禁止新增交易'
  },
  {
    code: 'ACCOUNT_LICENSE',
    label: '开户许可证 / 基本存款账户信息',
    necessity: 'required',
    expiredEffect: '禁止结算划付'
  },
  {
    code: 'FOOD_LICENSE',
    label: '食品经营许可证',
    necessity: 'category',
    expiredEffect: '关闭该类目（存量交易不受影响）'
  },
  {
    code: 'ICP_LICENSE',
    label: 'ICP / EDI 许可证',
    necessity: 'category',
    expiredEffect: '关闭该类目'
  },
  {
    code: 'SPECIAL_LICENSE',
    label: '特殊行业许可',
    necessity: 'category',
    expiredEffect: '关闭该类目'
  },
  {
    code: 'STORE_PHOTO',
    label: '门店照片 / 经营场所证明',
    necessity: 'channel',
    expiredEffect: '报备可能被拒'
  }
]

/**
 * 类目 → 必备资质（§6.12.2 / §6.12.5 联动）。
 *
 * 这张表是"类目资质不允许人工跳过"的落点：类目开通前逐项校验资质齐备且在有效期内，
 * 缺件时类目不可开通。**跳过一次等于把合规风险转嫁给渠道**，所以界面不给跳过按钮。
 */
export const CATEGORY_REQUIRED_QUALS: readonly {
  readonly category_code: string
  readonly category_name: string
  readonly required: readonly string[]
}[] = [
  { category_code: '5812', category_name: '餐饮（正餐）', required: ['BUSINESS_LICENSE', 'FOOD_LICENSE'] },
  { category_code: '5814', category_name: '餐饮（快餐/奶茶）', required: ['BUSINESS_LICENSE', 'FOOD_LICENSE'] },
  { category_code: '5411', category_name: '便利店 / 超市', required: ['BUSINESS_LICENSE', 'FOOD_LICENSE'] },
  { category_code: '6513', category_name: '物业 / 房产管理', required: ['BUSINESS_LICENSE'] },
  { category_code: '7372', category_name: '互联网信息服务', required: ['BUSINESS_LICENSE', 'ICP_LICENSE'] },
  { category_code: '8011', category_name: '医疗健康', required: ['BUSINESS_LICENSE', 'SPECIAL_LICENSE'] }
]

export interface CategoryGate {
  readonly category_code: string
  readonly category_name: string
  readonly openable: boolean
  readonly missing: readonly string[]
  readonly expired: readonly string[]
}

/**
 * 类目开通闸门判定（纯函数）。
 *
 * 三个结果分开给：缺件 / 已过期 / 可开通。
 * 合并成"不满足条件"会让商户不知道该补哪一张证。
 */
export function evaluateCategoryGates(
  rows: readonly QualificationRow[]
): readonly CategoryGate[] {
  return CATEGORY_REQUIRED_QUALS.map((item) => {
    const missing: string[] = []
    const expired: string[] = []
    for (const code of item.required) {
      const found = rows.filter((row) => row.qual_type === code)
      if (found.length === 0) {
        missing.push(QUALIFICATION_TYPES.find((type) => type.code === code)?.label ?? code)
        continue
      }
      if (found.every((row) => row.status === 'EXPIRED' || row.status === 'REJECTED')) {
        expired.push(QUALIFICATION_TYPES.find((type) => type.code === code)?.label ?? code)
      }
    }
    return {
      category_code: item.category_code,
      category_name: item.category_name,
      openable: missing.length === 0 && expired.length === 0,
      missing,
      expired
    }
  })
}

/** 到期日 → 剩余天数（展示用日差；不是金额计算）。 */
export function daysToExpire(validTo: string, now: Date = new Date()): number | null {
  const target = Date.parse(`${validTo}T23:59:59+08:00`)
  if (Number.isNaN(target)) return null
  return Math.floor((target - now.getTime()) / 86_400_000)
}

/** 预警档位文案：30/15/7 三档 + 已过期，逐档说清，不笼统写"即将到期"。 */
export function expireHint(days: number | null): {
  readonly label: string
  readonly tone: 'down' | 'warn' | 'neutral'
} {
  if (days === null) return { label: '到期日未知', tone: 'neutral' }
  if (days < 0) return { label: `已过期 ${-days} 天，新增交易被限制`, tone: 'down' }
  if (days === 0) return { label: '今天到期', tone: 'down' }
  if (days <= 7) return { label: `距到期 ${days} 天（7 天预警）`, tone: 'down' }
  if (days <= 15) return { label: `距到期 ${days} 天（15 天预警）`, tone: 'warn' }
  if (days <= 30) return { label: `距到期 ${days} 天（30 天预警）`, tone: 'warn' }
  return { label: `距到期 ${days} 天`, tone: 'neutral' }
}

export const ANNUAL_CHECK_LABEL: Readonly<Record<string, string>> = {
  PASSED: '已年检',
  PENDING: '待年检',
  OVERDUE: '年检逾期',
  NOT_REQUIRED: '无需年检'
}
