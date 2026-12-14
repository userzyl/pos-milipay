/**
 * 敏感字段脱敏（02/20、08 §11）。
 *
 * 前端脱敏是兜底，服务端 DTO 裁剪才是主防线；无权限字段应整列跳过（P3-11）。
 */

/** 无权限时必须整列跳过的字段名（按后端 snake_case 登记）。 */
export const SENSITIVE_FIELDS: ReadonlySet<string> = new Set([
  'app_secret',
  'secret',
  'password',
  'old_password',
  'new_password',
  'id_card_no',
  'legal_person_id_no',
  'bank_card_no',
  'settlement_account_no',
  'channel_cost',
  'cost_rate',
  'cost_fen'
])

export function isSensitiveField(field: string): boolean {
  return SENSITIVE_FIELDS.has(field)
}

function keepTail(value: string, head: number, tail: number): string {
  if (value.length <= head + tail) {
    return '*'.repeat(value.length)
  }
  return `${value.slice(0, head)}${'*'.repeat(value.length - head - tail)}${value.slice(-tail)}`
}

/** 手机号：138****8000。 */
export function maskMobile(value: string | null | undefined): string {
  if (!value) return ''
  return keepTail(value, 3, 4)
}

/** 证件号：前 4 后 4。 */
export function maskIdCard(value: string | null | undefined): string {
  if (!value) return ''
  return keepTail(value, 4, 4)
}

/** 密钥/账号：只保留末 4 位（08 §4.1 七条硬规则）。 */
export function maskSecret(value: string | null | undefined): string {
  if (!value) return ''
  return value.length <= 4 ? '*'.repeat(value.length) : `****${value.slice(-4)}`
}
