import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import PlansView from './PlansView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/saas', () => ({
  fetchPlans: vi.fn(),
  fetchPlanDetail: vi.fn(),
  savePlan: vi.fn()
}))

import { fetchPlans } from '@/api/saas'

const plan = {
  id: 1,
  plan_no: 'PLAN_BASIC',
  plan_name: '基础版',
  tier: 'BASIC',
  quota_txn: 10000,
  quota_mch: 10,
  quota_source: null,
  feature_json: '{"split":false}',
  sla_level: 'S1',
  support_level: 'EMAIL',
  price: 9900,
  status: 'ACTIVE'
}

describe('P-OP-10 PlansView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchPlans).mockReset()
  })

  it('渲染套餐列表、价格与状态', async () => {
    vi.mocked(fetchPlans).mockResolvedValue([plan])
    const wrapper = mount(PlansView)
    await flushPromises()
    expect(wrapper.text()).toContain('PLAN_BASIC')
    expect(wrapper.text()).toContain('99.00')
    expect(wrapper.text()).toContain('启用')
    expect(wrapper.text()).toContain('不限')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchPlans).mockResolvedValue([])
    const empty = mount(PlansView)
    await flushPromises()
    expect(empty.text()).toContain('暂无套餐')

    vi.mocked(fetchPlans).mockRejectedValue(new Error('套餐查询失败'))
    const failed = mount(PlansView)
    await flushPromises()
    expect(failed.text()).toContain('套餐查询失败')
  })

  it('无页面权限显示无访问权限；无写权限隐藏新建/编辑', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchPlans).mockResolvedValue([plan])
    const forbidden = mount(PlansView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation((code: string) => code !== 'saas.plan.write')
    const limited = mount(PlansView)
    await flushPromises()
    const labels = limited.findAll('button').map((button) => button.text())
    expect(labels).not.toContain('新建套餐')
    expect(labels).not.toContain('编辑')
  })
})
