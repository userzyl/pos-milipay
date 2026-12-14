import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import TradesView from './TradesView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/trade', () => ({
  fetchMerchantOrders: vi.fn(),
  fetchMerchantOrderDetail: vi.fn()
}))

import { fetchMerchantOrders } from '@/api/trade'

const order = {
  pay_no: 'PAY_MCH_001',
  out_trade_no: 'OUT_001',
  mch_no: 'MCH_001',
  app_id: 'APP_001',
  scene: 'NATIVE',
  amount: 5000,
  fee: 25,
  paid_amount: 5000,
  channel_code: 'wxpay',
  source_no: 'SRC_001',
  status: 'SUCCESS',
  channel_status: 'SUCCESS',
  expire_at: null,
  paid_at: null,
  created_at: '2026-12-06T10:00:00+08:00'
}

function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-MC-02 TradesView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchMerchantOrders).mockReset()
  })

  it('渲染商户交易列表', async () => {
    vi.mocked(fetchMerchantOrders).mockResolvedValue(page([order]))
    const wrapper = mount(TradesView)
    await flushPromises()
    expect(wrapper.text()).toContain('PAY_MCH_001')
    expect(wrapper.text()).toContain('50.00')
    expect(wrapper.text()).toContain('支付成功')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchMerchantOrders).mockResolvedValue(page([]))
    const empty = mount(TradesView)
    await flushPromises()
    expect(empty.text()).toContain('今日暂无交易')

    vi.mocked(fetchMerchantOrders).mockRejectedValue(new Error('交易查询失败'))
    const failed = mount(TradesView)
    await flushPromises()
    expect(failed.text()).toContain('交易查询失败')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchMerchantOrders).mockResolvedValue(page([order]))
    const wrapper = mount(TradesView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })
})
