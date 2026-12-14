import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import RiskRulesView from './RiskRulesView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/risk', () => ({
  fetchRiskRules: vi.fn(),
  fetchRiskRuleDetail: vi.fn(),
  publishRiskRule: vi.fn()
}))

import { fetchRiskRules } from '@/api/risk'

const rule = {
  id: 1,
  rule_no: 'RR_001',
  rule_version: 'v1',
  rule_type: 'ORDER',
  dimension: 'AMOUNT',
  condition_json: '{"gt":100000}',
  action: 'REVIEW',
  priority: 100,
  effective_from: '2026-12-01T00:00:00+08:00',
  status: 'EFFECTIVE'
}

describe('P-OP-08 RiskRulesView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchRiskRules).mockReset()
  })

  it('渲染风控规则列表', async () => {
    vi.mocked(fetchRiskRules).mockResolvedValue([rule])
    const wrapper = mount(RiskRulesView)
    await flushPromises()
    expect(wrapper.text()).toContain('RR_001')
    expect(wrapper.text()).toContain('AMOUNT')
    expect(wrapper.text()).toContain('生效中')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchRiskRules).mockResolvedValue([])
    const empty = mount(RiskRulesView)
    await flushPromises()
    expect(empty.text()).toContain('暂无风控规则')

    vi.mocked(fetchRiskRules).mockRejectedValue(new Error('风控查询失败'))
    const failed = mount(RiskRulesView)
    await flushPromises()
    expect(failed.text()).toContain('风控查询失败')
  })

  it('无页面权限显示无访问权限；无写权限隐藏新建/编辑', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchRiskRules).mockResolvedValue([rule])
    const forbidden = mount(RiskRulesView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation((code: string) => code !== 'risk.rule.update')
    const limited = mount(RiskRulesView)
    await flushPromises()
    const labels = limited.findAll('button').map((button) => button.text())
    expect(labels).not.toContain('新建规则')
    expect(labels).not.toContain('编辑')
  })
})
