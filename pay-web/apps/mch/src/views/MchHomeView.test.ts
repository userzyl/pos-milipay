import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import MchHomeView from './MchHomeView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/mch', () => ({ fetchMchHome: vi.fn(), fetchMchAnnouncements: vi.fn() }))

import { fetchMchAnnouncements, fetchMchHome } from '@/api/mch'

const home = {
  period: '2026-12-06',
  today_amount_fen: 100000,
  today_count: 5,
  abnormal_pending: 1,
  pending_settle_fen: 99000
}

describe('P-MC-01 MchHomeView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchMchHome).mockReset()
    vi.mocked(fetchMchAnnouncements).mockReset()
    vi.mocked(fetchMchAnnouncements).mockResolvedValue([])
  })

  it('渲染首页指标', async () => {
    vi.mocked(fetchMchHome).mockResolvedValue(home)
    const wrapper = mount(MchHomeView)
    await flushPromises()
    expect(wrapper.text()).toContain('1,000.00')
    expect(wrapper.text()).toContain('5')
  })

  it('展示平台公告标题与时间', async () => {
    vi.mocked(fetchMchHome).mockResolvedValue(home)
    vi.mocked(fetchMchAnnouncements).mockResolvedValue([
      {
        ann_no: 'ANN_001',
        scope: 'MCH',
        tenant_id: 't_1',
        title: '12 月结算周期调整',
        content_ref: 'doc_1',
        publish_at: '2026-12-06T09:00:00+08:00',
        expire_at: null,
        status: 'ONLINE'
      }
    ])
    const wrapper = mount(MchHomeView)
    await flushPromises()
    expect(wrapper.text()).toContain('12 月结算周期调整')
    expect(wrapper.text()).toContain('2026-12-06')
  })

  it('错误态与权限', async () => {
    vi.mocked(fetchMchHome).mockRejectedValue(new Error('首页失败'))
    const failed = mount(MchHomeView)
    await flushPromises()
    expect(failed.text()).toContain('首页失败')

    authMock.can.mockReturnValue(false)
    vi.mocked(fetchMchHome).mockResolvedValue(home)
    const forbidden = mount(MchHomeView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')
  })
})
