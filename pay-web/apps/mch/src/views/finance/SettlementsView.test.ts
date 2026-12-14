import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import SettlementsView from './SettlementsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/settle', () => ({
  fetchMerchantSettlements: vi.fn(),
  fetchMerchantSettlementDetail: vi.fn(),
  downloadMerchantSettlementCsv: vi.fn()
}))
vi.mock('@/api/download', () => ({ saveBlob: vi.fn() }))

import { downloadMerchantSettlementCsv, fetchMerchantSettlements } from '@/api/settle'
import { saveBlob } from '@/api/download'

const settlement = {
  settle_no: 'SET_MCH_001',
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
  created_at: '2026-12-01T10:00:00+08:00',
  calc_at: null,
  confirmed_by: 'admin',
  paid_at: '2026-12-02T10:00:00+08:00'
}

describe('P-MC-04 SettlementsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchMerchantSettlements).mockReset()
  })

  it('渲染结算记录与净额', async () => {
    vi.mocked(fetchMerchantSettlements).mockResolvedValue([settlement])
    const wrapper = mount(SettlementsView)
    await flushPromises()
    expect(wrapper.text()).toContain('SET_MCH_001')
    expect(wrapper.text()).toContain('497.00')
    expect(wrapper.text()).toContain('已结算')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchMerchantSettlements).mockResolvedValue([])
    const empty = mount(SettlementsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无结算记录')

    vi.mocked(fetchMerchantSettlements).mockRejectedValue(new Error('结算记录失败'))
    const failed = mount(SettlementsView)
    await flushPromises()
    expect(failed.text()).toContain('结算记录失败')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchMerchantSettlements).mockResolvedValue([settlement])
    const wrapper = mount(SettlementsView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })

  it('有下载权限才出现下载，点击后交给浏览器保存 CSV', async () => {
    vi.mocked(fetchMerchantSettlements).mockResolvedValue([settlement])
    vi.mocked(downloadMerchantSettlementCsv).mockResolvedValue(new Blob(['a,b']))
    const wrapper = mount(SettlementsView)
    await flushPromises()
    const button = wrapper.findAll('button').find((item) => item.text() === '下载')
    expect(button).toBeTruthy()
    await button?.trigger('click')
    await flushPromises()
    expect(vi.mocked(downloadMerchantSettlementCsv)).toHaveBeenCalledWith('SET_MCH_001')
    expect(vi.mocked(saveBlob)).toHaveBeenCalledTimes(1)
    expect(String(vi.mocked(saveBlob).mock.calls[0]?.[1])).toBe('settle-SET_MCH_001.csv')

    authMock.can.mockImplementation((code: string) => code !== 'mch.settlement.download')
    const limited = mount(SettlementsView)
    await flushPromises()
    expect(limited.findAll('button').map((item) => item.text())).not.toContain('下载')
  })
})
