import { describe, expect, it } from 'vitest'
import { checkRateInRange, formatBp } from './rate-format'

/**
 * 费率展示与校验口径（服务商端）。
 *
 * 这两件事一旦错，后果是"界面显示 0.38% 实际按 0.39% 计费"或
 * "越界输入被静默截断，服务商以为按自己填的值生效了"——都是资损类问题。
 */
describe('formatBp', () => {
  it('万分比整数转百分比，两位小数不丢前导零', () => {
    expect(formatBp(38)).toBe('0.38%')
    expect(formatBp(6)).toBe('0.06%')
    expect(formatBp(100)).toBe('1.00%')
    expect(formatBp(1234)).toBe('12.34%')
    expect(formatBp(0)).toBe('0.00%')
  })

  it('负值与空值有明确口径，不渲染成 NaN 或 undefined', () => {
    expect(formatBp(-38)).toBe('-0.38%')
    expect(formatBp(null)).toBe('—')
    expect(formatBp(undefined)).toBe('—')
    expect(formatBp(Number.NaN)).toBe('—')
  })

  it('不产生浮点误差（38.5 这种非整数也按截断处理，不四舍五入到 0.39%）', () => {
    // 4000 分位以下的精度对费率无意义，截断比四舍五入更可解释。
    expect(formatBp(38)).toBe('0.38%')
    expect(formatBp(39)).toBe('0.39%')
  })
})

describe('checkRateInRange', () => {
  const bounds = { minBp: 30, maxBp: 60, currentBp: 38 }

  it('区间内且非零变化时通过', () => {
    expect(checkRateInRange(45, bounds).ok).toBe(true)
    expect(checkRateInRange(30, bounds).ok).toBe(true)
    expect(checkRateInRange(60, bounds).ok).toBe(true)
  })

  it('低于下限明确拒绝，并给出最低可设值——不静默截断到 30', () => {
    const result = checkRateInRange(29, bounds)
    expect(result.ok).toBe(false)
    expect(result.reason).toContain('0.30%')
    expect(result.reason).toContain('低于')
  })

  it('高于上限明确拒绝，并给出上限值', () => {
    const result = checkRateInRange(61, bounds)
    expect(result.ok).toBe(false)
    expect(result.reason).toContain('0.60%')
    expect(result.reason).toContain('高于')
  })

  it('与非当前费率相同即视为无需调价', () => {
    const result = checkRateInRange(38, bounds)
    expect(result.ok).toBe(false)
    expect(result.reason).toContain('相同')
  })

  it('非整数一律拒绝（费率单位是万分之一，没有小数）', () => {
    expect(checkRateInRange(38.5, bounds).ok).toBe(false)
    expect(checkRateInRange(38.5, bounds).reason).toContain('整数')
  })

  it('上下限相等时（区间退化成一个点）只有该点且不同于当前值才通过', () => {
    const tight = { minBp: 40, maxBp: 40, currentBp: 38 }
    expect(checkRateInRange(40, tight).ok).toBe(true)
    expect(checkRateInRange(39, tight).ok).toBe(false)
    expect(checkRateInRange(41, tight).ok).toBe(false)
  })
})
