/**
 * 金额展示口径（F10 §6、F11 §4.1）。
 *
 * 只做“分 → 展示串”的字符串换算，不做任何浮点乘除。
 * 优先使用服务端下发的 `*_display`；缺失时在开发环境告警，并由整数分生成展示串。
 */

export interface MoneyInput {
  /** 服务端展示串，优先使用。 */
  readonly display?: string | null
  /** 整数分；仅在无 display 时用于展示换算。 */
  readonly amountFen?: number | null
}

export interface MoneyFormatOptions {
  /** 是否保留千分位，默认 true。 */
  readonly grouping?: boolean
  /** 无值时的占位符，默认 “—”。 */
  readonly placeholder?: string
}

function isDevEnvironment(): boolean {
  return typeof process === 'undefined' || process.env['NODE_ENV'] !== 'production'
}

function warnMissingDisplay(): void {
  if (isDevEnvironment()) {
    console.warn(
      '[shared/money] 响应缺少 *_display，已按整数分生成展示串；请检查服务端字段白名单。'
    )
  }
}

/**
 * 整数分转展示串：用字符串切片完成，避免 `fen / 100` 的浮点误差。
 * 例：123456 → 1,234.56；-5 → -0.05；0 → 0.00。
 */
export function formatFen(amountFen: number, grouping = true): string {
  if (!Number.isSafeInteger(amountFen)) {
    throw new TypeError('amountFen 必须是安全整数（分）')
  }
  const negative = amountFen < 0
  const digits = Math.abs(amountFen).toString().padStart(3, '0')
  const integerPart = digits.slice(0, -2)
  const fractionPart = digits.slice(-2)
  const grouped = grouping ? integerPart.replace(/\B(?=(\d{3})+(?!\d))/g, ',') : integerPart
  return `${negative ? '-' : ''}${grouped}.${fractionPart}`
}

/**
 * 金额展示。服务端 `display` 是唯一权威；无 display 时才用整数分兜底。
 */
export function formatMoney(input: MoneyInput, options: MoneyFormatOptions = {}): string {
  const placeholder = options.placeholder ?? '—'
  const display = input.display?.trim()
  if (display) {
    return display
  }
  if (input.amountFen === null || input.amountFen === undefined) {
    return placeholder
  }
  warnMissingDisplay()
  return formatFen(input.amountFen, options.grouping ?? true)
}
