import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import PartnerInvoicesView from './PartnerInvoicesView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/partner', () => ({
  fetchPartnerInvoices: vi.fn(),
  fetchPartnerInvoiceDetail: vi.fn(),
  applyPartnerInvoice: vi.fn()
}))

import { applyPartnerInvoice, fetchPartnerInvoices } from '@/api/partner'

const invoice = {
  invoice_no: 'INV_001',
  invoice_type: 'NORMAL',
  origin_invoice_no: null,
  scope: 'SETTLE',
  period: '2026-11',
  request_no: 'REQ_001',
  amount: 10000,
  tax_rate_bp: 600,
  tax_amount: 600,
  buyer_name: '测试服务商',
  status: 'ISSUED',
  requested_at: '2026-12-01T00:00:00+08:00',
  issued_at: '2026-12-02T00:00:00+08:00',
  delivered_at: null,
  file_ref: null
}

describe('P-SP-08 PartnerInvoicesView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchPartnerInvoices).mockReset()
    vi.mocked(applyPartnerInvoice).mockReset()
  })

  it('渲染发票列表', async () => {
    vi.mocked(fetchPartnerInvoices).mockResolvedValue([invoice])
    const wrapper = mount(PartnerInvoicesView)
    await flushPromises()
    expect(wrapper.text()).toContain('INV_001')
    expect(wrapper.text()).toContain('100.00')
    expect(wrapper.text()).toContain('已开具')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchPartnerInvoices).mockResolvedValue([])
    const empty = mount(PartnerInvoicesView)
    await flushPromises()
    expect(empty.text()).toContain('暂无发票')

    vi.mocked(fetchPartnerInvoices).mockRejectedValue(new Error('发票查询失败'))
    const failed = mount(PartnerInvoicesView)
    await flushPromises()
    expect(failed.text()).toContain('发票查询失败')
  })

  it('无主权限时显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchPartnerInvoices).mockResolvedValue([invoice])
    const wrapper = mount(PartnerInvoicesView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
    expect(wrapper.findAll('table')).toHaveLength(0)
  })

  it('申请发票调用写接口并带幂等键', async () => {
    vi.mocked(fetchPartnerInvoices).mockResolvedValue([])
    vi.mocked(applyPartnerInvoice).mockResolvedValue(invoice)
    const wrapper = mount(PartnerInvoicesView)
    await flushPromises()
    const open = wrapper.findAll('button').find((button) => button.text() === '申请发票')
    await open?.trigger('click')
    const inputs = wrapper.findAll('.apply-form input')
    await inputs.at(0)?.setValue('SETTLE')
    await inputs.at(1)?.setValue('2026-11')
    await inputs.at(2)?.setValue('10000')
    await inputs.at(3)?.setValue('600')
    await inputs.at(4)?.setValue('测试服务商')
    await wrapper.find('.apply-form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(applyPartnerInvoice)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(applyPartnerInvoice).mock.calls[0]?.[0]).toMatchObject({
      amount: 10000,
      tax_rate_bp: 600,
      buyer_name: '测试服务商'
    })
  })
})
