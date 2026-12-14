import { describe, expect, it } from 'vitest'
import { checkAgentChain, checkRateIdentity, formatBp, type AgentProfitRule } from './rate-rules'

/**
 * 费率口径纯函数测试（需求 §1.2 恒等式 + §5.7.4 代理四条规则）。
 *
 * 这些断言直接对应需求 §5.7.6 的 7 条验收要点——如果这里的断言改了，
 * 一定是需求改了，不是实现改了。
 */
describe('恒等式校验（§1.2 硬规则 1）', () => {
  it('0.38 = 0.20 + 0.15 + 0.03 成立', () => {
    const result = checkRateIdentity({
      mch_rate_bp: 38,
      cost_bp: 20,
      sp_profit_bp: 15,
      platform_keep_bp: 3
    })
    expect(result.holds).toBe(true)
    expect(result.gap_bp).toBe(0)
    expect(result.derived_keep_bp).toBe(3)
    expect(result.reason).toBe('')
  })

  it('分润从 15 改到 16、留存不动时拒绝，并同时给出差额与留存应有值', () => {
    const result = checkRateIdentity({
      mch_rate_bp: 38,
      cost_bp: 20,
      sp_profit_bp: 16,
      platform_keep_bp: 3
    })
    expect(result.holds).toBe(false)
    expect(result.gap_bp).toBe(-1)
    // 只说"还差 0.01%"会让用户去改成本；所以同时给出留存应为多少
    expect(result.reason).toContain('还差 0.01%')
    expect(result.reason).toContain('不能单独调高')
    expect(result.derived_keep_bp).toBe(2)
  })

  it('商户费率低于通道成本时给"低于最低成本"而不是笼统的"不成立"', () => {
    const result = checkRateIdentity({
      mch_rate_bp: 18,
      cost_bp: 20,
      sp_profit_bp: 15,
      platform_keep_bp: -17
    })
    expect(result.holds).toBe(false)
    expect(result.reason).toContain('低于号源最低成本 0.20%')
  })

  it('留存被单独调低导致多出部分时，指出"钱不能凭空多出来"', () => {
    const result = checkRateIdentity({
      mch_rate_bp: 38,
      cost_bp: 20,
      sp_profit_bp: 15,
      platform_keep_bp: 1
    })
    expect(result.holds).toBe(false)
    expect(result.gap_bp).toBe(2)
    expect(result.reason).toContain('无处归属')
    expect(result.reason).toContain('不能单独调低')
  })

  it('formatBp 全程整数运算，不经过浮点', () => {
    expect(formatBp(38)).toBe('0.38%')
    expect(formatBp(3)).toBe('0.03%')
    expect(formatBp(100)).toBe('1.00%')
    expect(formatBp(0)).toBe('0.00%')
    expect(formatBp(-5)).toBe('-0.05%')
  })
})

const rule = (
  agent_no: string,
  profit_bp: number,
  parent_agent_no: string | null,
  level: AgentProfitRule['level'] = 2
): AgentProfitRule => ({
  agent_no,
  agent_name: agent_no,
  level,
  profit_bp,
  parent_agent_no
})

describe('代理分润链校验（§5.7.4 四条）', () => {
  it('逐级递减且合计未超时通过', () => {
    const result = checkAgentChain([rule('A', 9, null), rule('B', 5, 'A', 3)], 15)
    expect(result.ok).toBe(true)
    expect(result.allocated_bp).toBe(14)
    expect(result.remain_bp).toBe(1)
  })

  it('相等允许（下级 == 上级）', () => {
    const result = checkAgentChain([rule('A', 9, null), rule('B', 9, 'A', 3)], 15)
    expect(result.violations.filter((v) => v.code === 'INVERSION')).toHaveLength(0)
  })

  it('倒挂拒绝：二级 20bp 高于服务商应得 15bp', () => {
    const result = checkAgentChain([rule('A', 20, null)], 15)
    expect(result.ok).toBe(false)
    expect(result.violations.some((v) => v.code === 'INVERSION')).toBe(true)
    expect(result.violations[0]?.message).toContain('服务商应得 0.15%')
  })

  it('第 4 级提交即拒绝，不提供只读后门', () => {
    const result = checkAgentChain([rule('A', 3, null, 4)], 15)
    expect(result.ok).toBe(false)
    expect(result.violations[0]?.code).toBe('LEVEL_EXCEED')
    expect(result.violations[0]?.message).toContain('硬约束 3 级')
  })

  it('合计超限拒绝，并给出最大可设值', () => {
    const result = checkAgentChain([rule('A', 9, null), rule('B', 9, 'A', 3)], 15)
    expect(result.ok).toBe(false)
    expect(result.violations.some((v) => v.code === 'SUM_EXCEED')).toBe(true)
    expect(result.allocated_bp).toBe(18)
    expect(result.remain_bp).toBe(0)
    // 超限时 max_allowed 给的是服务商应得总额，而不是"剩余 0"——
    // 界面上要告诉用户"最多能设到多少总比例"，0 没有信息量。
    expect(result.max_allowed_bp).toBe(15)
  })
})
