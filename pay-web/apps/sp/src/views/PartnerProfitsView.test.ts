import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import PartnerProfitsView from './PartnerProfitsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/partner', () => ({
  fetchPartnerProfits: vi.fn(),
  fetchPartnerProfitDetail: vi.fn()
}))

import { fetchPartnerProfits } from '@/api/partner'

const profit = {
  profit_no: 'PF_SP_001',
  tenant_id: 't_1',
  period: '2026-11',
  sp_no: 'SP_001',
  agent_level: 1,
  base_amount: 100000,
  rate_bp: 30,
  amount: 300,
  rule_version: 'v1',
  sum_check: 1,
  status: 'CONFIRMED',
  confirmed_by: 'admin',
  confirmed_at: '2026-12-01T00:00:00+08:00',
  created_at: '2026-12-01T00:00:00+08:00'
}

describe('P-SP-06 PartnerProfitsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchPartnerProfits).mockReset()
  })

  it('渲染本服务商分润单', async () => {
    vi.mocked(fetchPartnerProfits).mockResolvedValue([profit])
    const wrapper = mount(PartnerProfitsView)
    await flushPromises()
    expect(wrapper.text()).toContain('PF_SP_001')
    expect(wrapper.text()).toContain('3.00')
    expect(wrapper.text()).toContain('已确认')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchPartnerProfits).mockResolvedValue([])
    const empty = mount(PartnerProfitsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无分润单')

    vi.mocked(fetchPartnerProfits).mockRejectedValue(new Error('分润查询失败'))
    const failed = mount(PartnerProfitsView)
    await flushPromises()
    expect(failed.text()).toContain('分润查询失败')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchPartnerProfits).mockResolvedValue([profit])
    const wrapper = mount(PartnerProfitsView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })
})
