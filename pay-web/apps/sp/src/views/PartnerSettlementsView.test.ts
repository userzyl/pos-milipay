import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import PartnerSettlementsView from './PartnerSettlementsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/partner', () => ({
  fetchPartnerSettlements: vi.fn(),
  fetchPartnerSettlementDetail: vi.fn()
}))

import { fetchPartnerSettlements } from '@/api/partner'

const settlement = {
  settle_no: 'SET_SP_001',
  tenant_id: 't_1',
  period: '2026-11',
  cycle: 'MONTH',
  gross: 50000,
  fee: 300,
  refund_amt: 0,
  adjust_amt: 0,
  net: 49700,
  split_amount: 0,
  penalty_and_arrears: 0,
  status: 'PAID',
  created_at: '2026-12-01T00:00:00+08:00',
  calc_at: null,
  confirmed_by: null,
  paid_at: '2026-12-02T00:00:00+08:00'
}

describe('P-SP-07 PartnerSettlementsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchPartnerSettlements).mockReset()
  })

  it('渲染本服务商结算单', async () => {
    vi.mocked(fetchPartnerSettlements).mockResolvedValue([settlement])
    const wrapper = mount(PartnerSettlementsView)
    await flushPromises()
    expect(wrapper.text()).toContain('SET_SP_001')
    expect(wrapper.text()).toContain('497.00')
    expect(wrapper.text()).toContain('已结算')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchPartnerSettlements).mockResolvedValue([])
    const empty = mount(PartnerSettlementsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无结算单')

    vi.mocked(fetchPartnerSettlements).mockRejectedValue(new Error('结算查询失败'))
    const failed = mount(PartnerSettlementsView)
    await flushPromises()
    expect(failed.text()).toContain('结算查询失败')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchPartnerSettlements).mockResolvedValue([settlement])
    const wrapper = mount(PartnerSettlementsView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })
})
