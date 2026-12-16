import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import RouteRuleListView from './RouteRuleListView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/route', () => ({
  fetchRouteRules: vi.fn(),
  fetchRouteRuleDetail: vi.fn(),
  saveRouteRule: vi.fn(),
  decideRoute: vi.fn()
}))

import { fetchRouteRules } from '@/api/route'

const rule = {
  id: 1,
  rule_no: 'R_001',
  rule_name: '默认规则',
  priority: 100,
  scene_code: 'NATIVE',
  category_code: '5411',
  amount_min: 100,
  amount_max: 100000,
  region_code: null,
  target_json: '{"source_no":"SRC_1"}',
  version: 'v1',
  effective_from: '2026-12-01T00:00:00+08:00',
  status: 'EFFECTIVE',
  created_at: '2026-12-01T00:00:00+08:00'
}

describe('P-OP-05 路由规则（独立页面）', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchRouteRules).mockReset()
  })

  it('渲染规则列表、金额区间与状态', async () => {
    vi.mocked(fetchRouteRules).mockResolvedValue([rule])
    const wrapper = mount(RouteRuleListView)
    await flushPromises()
    expect(wrapper.text()).toContain('R_001')
    expect(wrapper.text()).toContain('1.00 ~ 1,000.00')
    expect(wrapper.text()).toContain('生效中')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchRouteRules).mockResolvedValue([])
    const empty = mount(RouteRuleListView)
    await flushPromises()
    expect(empty.text()).toContain('暂无路由规则')

    vi.mocked(fetchRouteRules).mockRejectedValue(new Error('路由查询失败'))
    const failed = mount(RouteRuleListView)
    await flushPromises()
    expect(failed.text()).toContain('路由查询失败')
  })

  it('无页面权限显示无访问权限；无写权限隐藏新建/编辑', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchRouteRules).mockResolvedValue([rule])
    const forbidden = mount(RouteRuleListView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation((code: string) => code !== 'route.rule.write')
    const limited = mount(RouteRuleListView)
    await flushPromises()
    const labels = limited.findAll('button').map((button) => button.text())
    expect(labels).not.toContain('新建规则')
    expect(labels).not.toContain('编辑')
  })
})
