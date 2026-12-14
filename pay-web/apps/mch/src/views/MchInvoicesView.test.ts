import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import MchInvoicesView from './MchInvoicesView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/mch', () => ({
  fetchMchInvoices: vi.fn(),
  fetchMchInvoiceDetail: vi.fn(),
  applyMchInvoice: vi.fn()
}))

import { applyMchInvoice, fetchMchInvoices } from '@/api/mch'

const invoice = {
  invoice_no: 'INV_001',
  invoice_type: 'NORMAL',
  origin_invoice_no: null,
  scope: 'SETTLE',
  period: '2026-11',
  request_no: 'REQ_1',
  amount: 10000,
  tax_rate_bp: 600,
  tax_amount: 600,
  buyer_name: '商户',
  status: 'ISSUED',
  requested_at: '2026-12-01T00:00:00+08:00',
  issued_at: null,
  delivered_at: null,
  file_ref: null
}

describe('P-MC-06 MchInvoicesView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchMchInvoices).mockReset()
    vi.mocked(applyMchInvoice).mockReset()
  })

  it('渲染发票列表', async () => {
    vi.mocked(fetchMchInvoices).mockResolvedValue([invoice])
    const wrapper = mount(MchInvoicesView)
    await flushPromises()
    expect(wrapper.text()).toContain('INV_001')
    expect(wrapper.text()).toContain('100.00')
    expect(wrapper.text()).toContain('已开具')
  })

  it('空态、错误态与权限', async () => {
    vi.mocked(fetchMchInvoices).mockResolvedValue([])
    const empty = mount(MchInvoicesView)
    await flushPromises()
    expect(empty.text()).toContain('暂无发票')

    vi.mocked(fetchMchInvoices).mockRejectedValue(new Error('发票失败'))
    const failed = mount(MchInvoicesView)
    await flushPromises()
    expect(failed.text()).toContain('发票失败')

    authMock.can.mockReturnValue(false)
    const forbidden = mount(MchInvoicesView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')
  })

  it('申请发票调用写接口', async () => {
    vi.mocked(fetchMchInvoices).mockResolvedValue([])
    vi.mocked(applyMchInvoice).mockResolvedValue(invoice)
    const wrapper = mount(MchInvoicesView)
    await flushPromises()
    const open = wrapper.findAll('button').find((button) => button.text() === '申请发票')
    await open?.trigger('click')
    const inputs = wrapper.findAll('.apply-form input')
    await inputs.at(1)?.setValue('2026-11')
    await inputs.at(2)?.setValue('10000')
    await inputs.at(3)?.setValue('600')
    await inputs.at(4)?.setValue('商户')
    await wrapper.find('.apply-form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(applyMchInvoice)).toHaveBeenCalledTimes(1)
  })
})
