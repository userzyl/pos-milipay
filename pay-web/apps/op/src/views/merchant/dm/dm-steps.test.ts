import { describe, expect, it } from 'vitest'
import { DM_STEPS, reachableStep, stepBlockReason } from './dm-steps'

/**
 * 五步建档的顺序约束（需求 §7.1.1）。
 *
 * 这些断言存在的理由：**"不允许跳步"是服务端与前端共同的义务**。
 * 前端若只靠"下一步"按钮的 disabled，运营仍可通过步骤条直接点进第 4 步，
 * 于是出现"未签约却配了合单"这种既过不了验收、又要回滚的状态。
 */
describe('直连建档五步', () => {
  it('顺序固定：建档 → 渠道签约 → 独立结算 → 能力开通 → 账号初始化', () => {
    expect(DM_STEPS.map((step) => step.code)).toEqual([
      'archive',
      'sign',
      'settle',
      'capability',
      'admin'
    ])
    expect(DM_STEPS.map((step) => step.no)).toEqual([1, 2, 3, 4, 5])
  })

  it('每步都带"缺失后果"，且为需求原文', () => {
    const consequences = DM_STEPS.map((step) => step.consequence)
    expect(consequences).toEqual([
      '无档案无法签约',
      '有档案也发不出交易',
      '能收款不能结算',
      '对应能力不可用',
      '无人可登录'
    ])
  })

  it('第 2 步未完成时不能进第 3 步，且给出缺哪一步', () => {
    const reason = stepBlockReason('settle', ['archive'])
    expect(reason).toContain('第 2 步')
    expect(reason).toContain('渠道签约')
    expect(reason).toContain('不能进入「独立结算配置」')
  })

  it('可进入的最大步 = 已完成连续前缀 + 1', () => {
    expect(reachableStep([])).toBe(1)
    expect(reachableStep(['archive'])).toBe(2)
    expect(reachableStep(['archive', 'sign'])).toBe(3)
    // 中间缺一步时只认连续前缀：archive + settle 不能直接跳到 capability。
    expect(reachableStep(['archive', 'settle'])).toBe(2)
    expect(reachableStep(['archive', 'sign', 'settle', 'capability', 'admin'])).toBe(6)
  })
})
