import { describe, expect, it } from 'vitest'
import {
  TRIAL_DAYS,
  TRIAL_EXCLUDED,
  TRIAL_REMIND_DAYS,
  canConvertToPaid,
  convertGaps,
  shouldRemindConvert,
  trialRemainingDays
} from './trial'

/**
 * 试用与转正口径（需求 §5.1.1）。
 *
 * 这些函数是"试用还剩多久 / 能不能转正"的唯一判据。它们出错不是界面难看，
 * 而是让一个四项不齐的主体转正收真钱，或让一个本该提醒的人错过窗口。
 */

describe('试用期时长与提醒窗口', () => {
  it('30 个自然日、到期前 7 天提醒', () => {
    expect(TRIAL_DAYS).toBe(30)
    expect(TRIAL_REMIND_DAYS).toBe(7)
  })

  it('提醒窗口是"小于等于 7 天"，含已到期', () => {
    expect(shouldRemindConvert(8)).toBe(false)
    expect(shouldRemindConvert(7)).toBe(true)
    expect(shouldRemindConvert(1)).toBe(true)
    // 已到期也必须提醒：否则到期用户看不到任何提示
    expect(shouldRemindConvert(0)).toBe(true)
  })

  it('剩余天数向上取整到自然日，到期或过期一律返回 0 而不是负数', () => {
    const now = new Date('2026-12-08T00:00:00+08:00')
    expect(trialRemainingDays('2027-01-07T00:00:00+08:00', now)).toBe(30)
    // 不足一天也要算 1 天（避免显示"剩 0 天"其实还有 20 小时）
    expect(trialRemainingDays('2026-12-08T03:00:00+08:00', now)).toBe(1)
    // 负数会让界面出现"还剩 -3 天"，读起来像系统算错了
    expect(trialRemainingDays('2026-12-01T00:00:00+08:00', now)).toBe(0)
    expect(trialRemainingDays('not-a-date', now)).toBe(0)
  })
})

describe('转正四项（缺一不可）', () => {
  const allReady = {
    contract: true,
    rate_confirm: true,
    deposit_rule: true,
    kyc_passed: true
  } as const

  it('四项齐备才允许转正', () => {
    expect(canConvertToPaid(allReady)).toBe(true)
    expect(convertGaps(allReady)).toEqual([])
  })

  it('缺任一项都不允许，且逐项点名缺什么', () => {
    const value = { ...allReady, rate_confirm: false, deposit_rule: false }
    expect(canConvertToPaid(value)).toBe(false)
    const gaps = convertGaps(value)
    expect(gaps).toHaveLength(2)
    // 必须能直接拿去催办：点出文件名，而不是"材料未齐"
    expect(gaps.join()).toContain('费率确认书')
    expect(gaps.join()).toContain('保证金')
  })

  it('四项全缺时列出四条', () => {
    expect(
      convertGaps({
        contract: false,
        rate_confirm: false,
        deposit_rule: false,
        kyc_passed: false
      })
    ).toHaveLength(4)
  })

  it('试用期能力边界固定为三项排除', () => {
    expect(TRIAL_EXCLUDED).toEqual(['分账', '白标', '批量导出'])
  })
})
