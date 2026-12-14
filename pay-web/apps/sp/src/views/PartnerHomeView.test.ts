import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import PartnerHomeView from './PartnerHomeView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/partner', () => ({
  fetchPartnerHome: vi.fn(),
  fetchPartnerAnnouncements: vi.fn()
}))

import { fetchPartnerAnnouncements, fetchPartnerHome } from '@/api/partner'

const home = {
  period: '2026-12',
  merchant_count: 12,
  trade_amount_fen: 1234500,
  trade_count: 88,
  abnormal_pending: 2,
  profit_pending_fen: 9900,
  profit_pending_count: 3
}

describe('P-SP-01 PartnerHomeView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchPartnerHome).mockReset()
    vi.mocked(fetchPartnerAnnouncements).mockReset()
    vi.mocked(fetchPartnerAnnouncements).mockResolvedValue([])
  })

  it('渲染首页聚合指标', async () => {
    vi.mocked(fetchPartnerHome).mockResolvedValue(home)
    const wrapper = mount(PartnerHomeView)
    await flushPromises()
    expect(wrapper.text()).toContain('12')
    expect(wrapper.text()).toContain('12,345.00')
    expect(wrapper.text()).toContain('99.00')
  })

  it('错误态可重试', async () => {
    vi.mocked(fetchPartnerHome).mockRejectedValue(new Error('首页查询失败'))
    const wrapper = mount(PartnerHomeView)
    await flushPromises()
    expect(wrapper.text()).toContain('首页查询失败')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    const wrapper = mount(PartnerHomeView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })
})
