import { describe, expect, it } from 'vitest'
import {
  TRIAL_DAYS,
  canConvertToPaid,
  convertGaps,
  prerequisiteGaps,
  prerequisitesPassed,
  shouldRemindConvert,
  trialRemainingDays
} from './sp-onboard'
import { combineGaps, combineReady, checkOwnerSentinel, deactivateBlockers } from './dm-admin'
import { DIRECT_OWNER_SENTINEL } from './dm-admin'

/**
 * 服务商入驻与直连商户的硬门（需求 §5.1、§5.1.1、§7.1）。
 *
 * 这些函数是"能不能放行"的唯一判据。它们出错的代价不是界面难看，
 * 而是让一个不该启用的主体开始收钱，或者让一个直连商户出现在服务商名下。
 */

describe('服务商开通前置三件（A 路径）', () => {
  it('三件齐备才通过', () => {
    expect(
      prerequisitesPassed({
        contract_effective: true,
        rate_confirm_effective: true,
        deposit_rule_configured: true
      })
    ).toBe(true)
  })

  it('缺任一件都不通过，且逐项列出缺什么', () => {
    const value = {
      contract_effective: true,
      rate_confirm_effective: false,
      deposit_rule_configured: false
    }
    expect(prerequisitesPassed(value)).toBe(false)
    const gaps = prerequisiteGaps(value)
    expect(gaps).toHaveLength(2)
    // 必须能直接拿去催办，所以要点名文件而不是说"前置未齐"
    expect(gaps.join()).toContain('费率确认书')
    expect(gaps.join()).toContain('保证金')
  })

  it('三件全缺时列出三条', () => {
    expect(
      prerequisiteGaps({
        contract_effective: false,
        rate_confirm_effective: false,
        deposit_rule_configured: false
      })
    ).toHaveLength(3)
  })
})

describe('试用期规则（B 路径）', () => {
  it('试用期 30 天，提醒窗口 7 天——这两个数是对外承诺', () => {
    expect(TRIAL_DAYS).toBe(30)
    expect(shouldRemindConvert(7)).toBe(true)
  })

  it('剩余天数向下取整到天，已过期返回 0 而不是负数', () => {
    const now = new Date('2026-12-09T00:00:00+08:00')
    expect(trialRemainingDays('2026-12-10T00:00:00+08:00', now)).toBe(1)
    expect(trialRemainingDays('2026-12-09T12:00:00+08:00', now)).toBe(1)
    // 已过期不能出现负数，否则界面会显示"剩余 -3 天"
    expect(trialRemainingDays('2026-12-01T00:00:00+08:00', now)).toBe(0)
  })

  it('非法日期返回 0，不返回 NaN', () => {
    expect(trialRemainingDays('not-a-date')).toBe(0)
  })

  it('刚过提醒阈值不提醒，进入 7 天内才提醒', () => {
    expect(shouldRemindConvert(8)).toBe(false)
    expect(shouldRemindConvert(7)).toBe(true)
    expect(shouldRemindConvert(0)).toBe(true)
  })

  it('转正四项缺一不可（合同/费率确认书/保证金/尽调）', () => {
    const full = {
      contract: true,
      rate_confirm: true,
      deposit_rule: true,
      kyc_passed: true
    }
    expect(canConvertToPaid(full)).toBe(true)

    for (const key of Object.keys(full) as (keyof typeof full)[]) {
      const missing = { ...full, [key]: false }
      expect(canConvertToPaid(missing), `${key} 缺失时不应允许转正`).toBe(false)
    }
  })

  it('转正缺口逐条列出，便于告知商户去补什么', () => {
    const gaps = convertGaps({
      contract: true,
      rate_confirm: false,
      deposit_rule: false,
      kyc_passed: true
    })
    expect(gaps).toHaveLength(2)
    expect(gaps.join()).toContain('费率确认书')
    expect(gaps.join()).toContain('保证金')
  })
})

describe('直连商户归属标识（§7.1.1 硬规则）', () => {
  it('哨兵值必须是 0', () => {
    expect(DIRECT_OWNER_SENTINEL).toBe(0)
  })

  it('0 通过', () => {
    expect(checkOwnerSentinel(0).ok).toBe(true)
  })

  it('非 0 一律拒绝，并在原因里带上实际值', () => {
    const result = checkOwnerSentinel('SP20260001')
    expect(result.ok).toBe(false)
    expect(result.reason).toContain('SP20260001')
  })

  it('空值与 undefined 拒绝——禁空是这条规则的一半', () => {
    expect(checkOwnerSentinel(null).ok).toBe(false)
    expect(checkOwnerSentinel(undefined).ok).toBe(false)
    expect(checkOwnerSentinel(null).reason).toContain('不能为空')
  })
})

describe('直连合单四前置（§7 表）', () => {
  const full = {
    protocol_signed: true,
    channel_supports: true,
    risk_clear: true,
    settle_configured: true
  }

  it('四项齐备才可开启合单', () => {
    expect(combineReady(full)).toBe(true)
  })

  it('任一项缺失都不可开启', () => {
    for (const key of Object.keys(full) as (keyof typeof full)[]) {
      expect(combineReady({ ...full, [key]: false }), `${key} 缺失时不应可开合单`).toBe(false)
    }
  })

  it('缺口说明指向具体前置项', () => {
    const gaps = combineGaps({ ...full, protocol_signed: false, settle_configured: false })
    expect(gaps).toHaveLength(2)
    expect(gaps.join()).toContain('协议')
    expect(gaps.join()).toContain('独立结算')
  })
})

describe('直连停用阻断项（§7.1.4）', () => {
  it('合单仍开启时必须先关——只停主体不停合单会继续产生分账', () => {
    const blockers = deactivateBlockers({
      combine_enabled: true,
      in_transit_combine_count: 0,
      open_refund_count: 0
    })
    expect(blockers).toHaveLength(1)
    expect(blockers[0]).toContain('合单能力仍开启')
  })

  it('在途合单与未结退款各自列出，不合并成一条', () => {
    const blockers = deactivateBlockers({
      combine_enabled: false,
      in_transit_combine_count: 3,
      open_refund_count: 2
    })
    expect(blockers).toHaveLength(2)
    expect(blockers.join()).toContain('3 笔')
    expect(blockers.join()).toContain('2 笔')
  })

  it('全部清空时无阻断项，可以停用', () => {
    expect(
      deactivateBlockers({
        combine_enabled: false,
        in_transit_combine_count: 0,
        open_refund_count: 0
      })
    ).toHaveLength(0)
  })
})
