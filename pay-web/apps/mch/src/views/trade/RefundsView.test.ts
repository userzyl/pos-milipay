import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import RefundsView from './RefundsView.vue'

const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/refund', () => ({
  fetchMerchantRefunds: vi.fn(),
  fetchMerchantRefundDetail: vi.fn(),
  applyMerchantRefund: vi.fn(),
  approveMerchantRefund: vi.fn(),
  executeMerchantRefund: vi.fn()
}))

import { applyMerchantRefund, fetchMerchantRefunds } from '@/api/refund'

const refund = {
  refund_no: 'REF_001',
  out_refund_no: 'OUT_REF_001',
  pay_no: 'PAY_001',
  amount: 1000,
  refundable_before: 5000,
  refundable_after: 4000,
  status: 'APPLIED',
  channel_refund_no: null
}

describe('P-MC-03 RefundsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    authMock.readonly = false
    vi.mocked(fetchMerchantRefunds).mockReset()
    vi.mocked(applyMerchantRefund).mockReset()
  })

  it('渲染退款列表与状态', async () => {
    vi.mocked(fetchMerchantRefunds).mockResolvedValue([refund])
    const wrapper = mount(RefundsView)
    await flushPromises()
    expect(wrapper.text()).toContain('REF_001')
    expect(wrapper.text()).toContain('10.00')
    expect(wrapper.text()).toContain('已申请')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchMerchantRefunds).mockResolvedValue([])
    const empty = mount(RefundsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无退款单')

    vi.mocked(fetchMerchantRefunds).mockRejectedValue(new Error('退款查询失败'))
    const failed = mount(RefundsView)
    await flushPromises()
    expect(failed.text()).toContain('退款查询失败')
  })

  it('无主权限时显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchMerchantRefunds).mockResolvedValue([refund])
    const wrapper = mount(RefundsView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
    expect(wrapper.findAll('table')).toHaveLength(0)
  })

  it('无退款申请权限时隐藏发起入口', async () => {
    authMock.can.mockImplementation((code: string) => code !== 'mch.refund.apply')
    vi.mocked(fetchMerchantRefunds).mockResolvedValue([refund])
    const wrapper = mount(RefundsView)
    await flushPromises()
    expect(wrapper.text()).not.toContain('发起退款')
  })

  it('提交退款申请调用写接口并带幂等键', async () => {
    vi.mocked(fetchMerchantRefunds).mockResolvedValue([])
    vi.mocked(applyMerchantRefund).mockResolvedValue(refund)
    const wrapper = mount(RefundsView)
    await flushPromises()

    await wrapper.find('button.primary-button').trigger('click')
    const inputs = wrapper.findAll('.apply-form input')
    await inputs.at(0)?.setValue('PAY_002')
    await inputs.at(1)?.setValue('OUT_REF_002')
    await inputs.at(2)?.setValue('2000')
    await wrapper.find('.apply-form').trigger('submit')
    await flushPromises()

    expect(vi.mocked(applyMerchantRefund)).toHaveBeenCalledTimes(1)
    const [payload, idempotencyKey] = vi.mocked(applyMerchantRefund).mock.calls[0] ?? []
    expect(payload).toMatchObject({ pay_no: 'PAY_002', amount: 2000 })
    expect(String(idempotencyKey)).toMatch(/^idem_/)
  })

  it('只读态隐藏发起、审核与执行', async () => {
    authMock.readonly = true
    vi.mocked(fetchMerchantRefunds).mockResolvedValue([refund])
    const wrapper = mount(RefundsView)
    await flushPromises()
    const labels = wrapper.findAll('button').map((button) => button.text())
    expect(labels).not.toContain('发起退款')
    expect(labels).not.toContain('审核')
  })
})
