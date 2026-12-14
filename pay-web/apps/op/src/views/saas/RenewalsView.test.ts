import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import RenewalsView from './RenewalsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/govern', () => ({
  fetchRenewals: vi.fn(),
  fetchRenewalDetail: vi.fn()
}))

import { fetchRenewals } from '@/api/govern'

const renewal = {
  tenant_id: 't_1',
  sub_no: 'SUB_001',
  plan_no: 'PLAN_BASIC',
  start_at: '2026-01-01T00:00:00+08:00',
  end_at: '2026-12-20T00:00:00+08:00',
  days_left: 14,
  renewal_stage: 'D30',
  risk_flag: null,
  result: null
}

function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-OP-16 RenewalsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchRenewals).mockReset()
  })

  it('渲染续约列表、剩余天数与阶段', async () => {
    vi.mocked(fetchRenewals).mockResolvedValue(page([renewal]))
    const wrapper = mount(RenewalsView)
    await flushPromises()
    expect(wrapper.text()).toContain('SUB_001')
    expect(wrapper.text()).toContain('14')
    expect(wrapper.text()).toContain('30 天内')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchRenewals).mockResolvedValue(page([]))
    const empty = mount(RenewalsView)
    await flushPromises()
    expect(empty.text()).toContain('90 天内暂无到期订阅')

    vi.mocked(fetchRenewals).mockRejectedValue(new Error('续约查询失败'))
    const failed = mount(RenewalsView)
    await flushPromises()
    expect(failed.text()).toContain('续约查询失败')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchRenewals).mockResolvedValue(page([renewal]))
    const wrapper = mount(RenewalsView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })
})
