import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DmHomeView from './DmHomeView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/dm', () => ({ fetchDmHome: vi.fn() }))

import { fetchDmHome } from '@/api/dm'

const home = {
  period: '2026-12-06',
  today_amount_fen: 500000,
  today_count: 10,
  abnormal_pending: 1,
  pending_settle_fen: 490000
}

describe('P-DM-01 DmHomeView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchDmHome).mockReset()
  })

  it('渲染直连首页指标', async () => {
    vi.mocked(fetchDmHome).mockResolvedValue(home)
    const wrapper = mount(DmHomeView)
    await flushPromises()
    expect(wrapper.text()).toContain('5,000.00')
    expect(wrapper.text()).toContain('10')
    expect(wrapper.text()).toContain('4,900.00')
  })

  it('错误态与无权限', async () => {
    vi.mocked(fetchDmHome).mockRejectedValue(new Error('首页失败'))
    const failed = mount(DmHomeView)
    await flushPromises()
    expect(failed.text()).toContain('首页失败')

    authMock.can.mockReturnValue(false)
    vi.mocked(fetchDmHome).mockResolvedValue(home)
    const forbidden = mount(DmHomeView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')
  })
})
