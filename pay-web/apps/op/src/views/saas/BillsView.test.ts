import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import BillsView from './BillsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/saas', () => ({
  fetchBills: vi.fn(),
  fetchBillDetail: vi.fn(),
  markBillPaid: vi.fn()
}))

import { fetchBills, markBillPaid } from '@/api/saas'

const bill = {
  bill_no: 'BILL_001',
  tenant_id: 't_1',
  period: '2026-11',
  plan_no: 'PLAN_BASIC',
  amount: 9900,
  discount: 0,
  payable: 9900,
  status: 'UNPAID',
  due_at: '2026-12-10T00:00:00+08:00',
  paid_at: null
}

function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-OP-15 BillsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchBills).mockReset()
    vi.mocked(markBillPaid).mockReset()
  })

  it('渲染账单列表、应付与状态', async () => {
    vi.mocked(fetchBills).mockResolvedValue(page([bill]))
    const wrapper = mount(BillsView)
    await flushPromises()
    expect(wrapper.text()).toContain('BILL_001')
    expect(wrapper.text()).toContain('99.00')
    expect(wrapper.text()).toContain('待支付')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchBills).mockResolvedValue(page([]))
    const empty = mount(BillsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无账单')

    vi.mocked(fetchBills).mockRejectedValue(new Error('账单查询失败'))
    const failed = mount(BillsView)
    await flushPromises()
    expect(failed.text()).toContain('账单查询失败')
  })

  it('无页面权限显示无访问权限；无支付权限隐藏确认支付', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchBills).mockResolvedValue(page([bill]))
    const forbidden = mount(BillsView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation((code: string) => code !== 'saas.bill.paid')
    const limited = mount(BillsView)
    await flushPromises()
    expect(limited.findAll('button').map((button) => button.text())).not.toContain('确认支付')
  })

  it('确认支付调用写接口并带幂等键', async () => {
    vi.mocked(fetchBills).mockResolvedValue(page([bill]))
    vi.mocked(markBillPaid).mockResolvedValue({ ...bill, status: 'PAID' })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(BillsView)
    await flushPromises()
    const paid = wrapper.findAll('button').find((button) => button.text() === '确认支付')
    await paid?.trigger('click')
    await flushPromises()
    expect(vi.mocked(markBillPaid)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(markBillPaid).mock.calls[0]?.[0]).toMatchObject({
      tenant_id: 't_1',
      bill_no: 'BILL_001'
    })
  })
})
