import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import PartnerSourcesView from './PartnerSourcesView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/partner', () => ({
  fetchPartnerSources: vi.fn(),
  fetchPartnerSourceDetail: vi.fn()
}))

import { fetchPartnerSources } from '@/api/partner'

const source = {
  source_no: 'SRC_SP_001',
  channel_code: 'wxpay',
  source_name: '服务商号源',
  owner_tenant_id: 't_1',
  status: 'EFFECTIVE',
  remain_quota: 5000,
  health_score: 95
}

describe('P-SP-03 PartnerSourcesView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchPartnerSources).mockReset()
  })

  it('渲染我的号源，不显示成本字段', async () => {
    vi.mocked(fetchPartnerSources).mockResolvedValue([source])
    const wrapper = mount(PartnerSourcesView)
    await flushPromises()
    expect(wrapper.text()).toContain('SRC_SP_001')
    expect(wrapper.text()).toContain('已生效')
    expect(wrapper.text()).not.toContain('成本率')
    expect(wrapper.text()).not.toContain('cost_rate')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchPartnerSources).mockResolvedValue([])
    const empty = mount(PartnerSourcesView)
    await flushPromises()
    expect(empty.text()).toContain('暂无号源')

    vi.mocked(fetchPartnerSources).mockRejectedValue(new Error('号源查询失败'))
    const failed = mount(PartnerSourcesView)
    await flushPromises()
    expect(failed.text()).toContain('号源查询失败')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchPartnerSources).mockResolvedValue([source])
    const wrapper = mount(PartnerSourcesView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })
})
