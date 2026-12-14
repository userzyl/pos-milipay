import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DmSettlementsView from './DmSettlementsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/dm', () => ({
  fetchDmSettlements: vi.fn(),
  fetchDmSettlementDetail: vi.fn()
}))

import { fetchDmSettlements } from '@/api/dm'

const settlement = {
  settle_no: 'SET_DM_001',
  tenant_id: 't_1',
  period: '2026-11',
  cycle: 'MONTH',
  gross: 100000,
  fee: 600,
  refund_amt: 0,
  adjust_amt: 0,
  net: 99400,
  split_amount: 0,
  penalty_and_arrears: 0,
  status: 'PAID',
  created_at: '2026-12-01T00:00:00+08:00',
  calc_at: null,
  confirmed_by: null,
  paid_at: '2026-12-02T00:00:00+08:00'
}

describe('P-DM-03 DmSettlementsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchDmSettlements).mockReset()
  })

  it('渲染直连结算记录', async () => {
    vi.mocked(fetchDmSettlements).mockResolvedValue([settlement])
    const wrapper = mount(DmSettlementsView)
    await flushPromises()
    expect(wrapper.text()).toContain('SET_DM_001')
    expect(wrapper.text()).toContain('994.00')
    expect(wrapper.text()).toContain('已结算')
  })

  it('空态、错误态与权限', async () => {
    vi.mocked(fetchDmSettlements).mockResolvedValue([])
    const empty = mount(DmSettlementsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无结算记录')

    vi.mocked(fetchDmSettlements).mockRejectedValue(new Error('结算失败'))
    const failed = mount(DmSettlementsView)
    await flushPromises()
    expect(failed.text()).toContain('结算失败')

    authMock.can.mockReturnValue(false)
    const forbidden = mount(DmSettlementsView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')
  })
})
