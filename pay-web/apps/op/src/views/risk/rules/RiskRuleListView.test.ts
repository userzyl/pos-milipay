import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import RiskRuleListView from './RiskRuleListView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/risk', () => ({
  fetchRiskRules: vi.fn(),
  fetchRiskRuleDetail: vi.fn(),
  publishRiskRule: vi.fn()
}))

import { fetchRiskRules } from '@/api/risk'

/**
 * mock 数据必须与 `/v1/admin/risk/rules` 的真实返回同形
 * （`FixtureRiskRule`：rule_no / rule_name / status / risk_level / scene /
 * threshold / action / version_no / hit_count）。
 *
 * 之前这里用的是另一套字段名（rule_version / rule_type / dimension / priority …）——
 * 类型上"通过"是因为类型定义也写错了，但接口其实一个都不返回，
 * 于是详情里 6 个字段空着、优先级渲染出 undefined。类型和 mock 一起错，测试就看不出来。
 */
const rule = {
  rule_no: 'RR_001',
  rule_name: '单笔大额拦截',
  status: 'ENABLED',
  risk_level: 'HIGH',
  scene: '支付',
  threshold: '单笔 ≥ ¥50,000',
  action: '人工复核',
  version_no: 4,
  hit_count: 12
}

describe('P-OP-08 风控规则（独立页面）', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchRiskRules).mockReset()
  })

  it('渲染风控规则列表', async () => {
    vi.mocked(fetchRiskRules).mockResolvedValue([rule])
    const wrapper = mount(RiskRuleListView)
    await flushPromises()
    expect(wrapper.text()).toContain('RR_001')
    expect(wrapper.text()).toContain('单笔大额拦截')
    expect(wrapper.text()).toContain('单笔 ≥ ¥50,000')
    // 状态码 ENABLED 必须显示成中文，不能是英文码
    expect(wrapper.text()).toContain('启用')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchRiskRules).mockResolvedValue([])
    const empty = mount(RiskRuleListView)
    await flushPromises()
    expect(empty.text()).toContain('暂无风控规则')

    vi.mocked(fetchRiskRules).mockRejectedValue(new Error('风控查询失败'))
    const failed = mount(RiskRuleListView)
    await flushPromises()
    expect(failed.text()).toContain('风控查询失败')
  })

  it('无页面权限显示无访问权限；无写权限隐藏新建/编辑', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchRiskRules).mockResolvedValue([rule])
    const forbidden = mount(RiskRuleListView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation((code: string) => code !== 'risk.rule.update')
    const limited = mount(RiskRuleListView)
    await flushPromises()
    const labels = limited.findAll('button').map((button) => button.text())
    expect(labels).not.toContain('新建规则')
    expect(labels).not.toContain('编辑')
  })
})
