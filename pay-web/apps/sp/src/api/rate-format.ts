/**
 * 费率展示口径（服务商端）。
 *
 * 费率在系统里一律用**万分比整数** `bp` 存储（如 38 = 0.38%），
 * 前端只做"整数 → 展示串"的字符串换算，**不做除法、不用 toFixed**
 * （与金额同一纪律：展示换算走字符串，避免浮点误差与四舍五入漂移）。
 *
 * 为什么不复用 op 端的 `rate-rules.ts`：那是平台侧的校验器，含成本构成与
 * 恒等式校验逻辑，**serverside 不应把它带给服务商端**——服务商不该看到
 * 成本项的存在，连函数签名都不该出现 `cost`。
 */

/** 万分比整数 → `0.38%`。用字符串切片，避免 `bp / 100` 的浮点问题。 */
export function formatBp(bp: number | null | undefined): string {
  if (bp === null || bp === undefined || !Number.isFinite(bp)) return '—'
  const integer = Math.trunc(bp)
  const negative = integer < 0
  const digits = Math.abs(integer).toString().padStart(3, '0')
  const whole = digits.slice(0, -2)
  const fraction = digits.slice(-2)
  return `${negative ? '-' : ''}${whole}.${fraction}%`
}

/**
 * 判断新费率是否落在可调区间内。
 *
 * 越界**不做静默截断**（需求 §5.7.5）——截断会让服务商误以为按自己填的值生效了。
 * 返回 `reason` 供界面直接展示，调用方不再拼文案。
 */
export function checkRateInRange(
  next: number,
  bounds: {
    readonly minBp: number
    readonly maxBp: number
    readonly currentBp: number
  }
): { readonly ok: boolean; readonly reason: string } {
  if (!Number.isInteger(next)) {
    return { ok: false, reason: '费率必须是整数（单位万分之一）' }
  }
  if (next < bounds.minBp) {
    return {
      ok: false,
      reason: `低于最低可设费率 ${formatBp(bounds.minBp)}，请联系平台商务`
    }
  }
  if (next > bounds.maxBp) {
    return { ok: false, reason: `高于可设上限 ${formatBp(bounds.maxBp)}` }
  }
  if (next === bounds.currentBp) {
    return { ok: false, reason: '新费率与当前费率相同，无需调价' }
  }
  return { ok: true, reason: '' }
}
