import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DmTradesView from './DmTradesView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/dm', () => ({
  fetchDmTrades: vi.fn(),
  fetchDmTradeDetail: vi.fn(),
  applyDmRefund: vi.fn()
}))

import { applyDmRefund, fetchDmTrades } from '@/api/dm'

const trade = {
  pay_no: 'PAY_DM_001',
  out_trade_no: 'OUT_001',
  mch_no: 'DM_001',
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

describe('P-DM-02 DmTradesView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchDmTrades).mockReset()
    vi.mocked(applyDmRefund).mockReset()
  })

  it('渲染直连交易列表', async () => {
    vi.mocked(fetchDmTrades).mockResolvedValue(page([trade]))
    const wrapper = mount(DmTradesView)
    await flushPromises()
    expect(wrapper.text()).toContain('PAY_DM_001')
    expect(wrapper.text()).toContain('50.00')
    expect(wrapper.text()).toContain('支付成功')
  })

  it('空态、错误态与权限', async () => {
    vi.mocked(fetchDmTrades).mockResolvedValue(page([]))
    const empty = mount(DmTradesView)
    await flushPromises()
    expect(empty.text()).toContain('今日暂无交易')

    vi.mocked(fetchDmTrades).mockRejectedValue(new Error('交易失败'))
    const failed = mount(DmTradesView)
    await flushPromises()
    expect(failed.text()).toContain('交易失败')

    authMock.can.mockReturnValue(false)
    const forbidden = mount(DmTradesView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')
  })

  it('退款申请调用写接口', async () => {
    vi.mocked(fetchDmTrades).mockResolvedValue(page([]))
    vi.mocked(applyDmRefund).mockResolvedValue({
      refund_no: 'REF_001',
      out_refund_no: 'OUT_REF_001',
      pay_no: 'PAY_DM_001',
      amount: 1000,
      refundable_before: 5000,
      refundable_after: 4000,
      status: 'APPLIED'
    })
    const wrapper = mount(DmTradesView)
    await flushPromises()
    const open = wrapper.findAll('button').find((button) => button.text() === '发起退款')
    await open?.trigger('click')
    const inputs = wrapper.findAll('.refund-form input')
    await inputs.at(0)?.setValue('PAY_DM_001')
    await inputs.at(1)?.setValue('OUT_REF_001')
    await inputs.at(2)?.setValue('1000')
    await wrapper.find('.refund-form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(applyDmRefund)).toHaveBeenCalledTimes(1)
  })
})
