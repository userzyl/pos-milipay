import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import TradeOrdersView from './TradeOrdersView.vue'

const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/trade', () => ({
  fetchAdminOrders: vi.fn(),
  fetchAdminOrderDetail: vi.fn(),
  closeAdminOrder: vi.fn(),
  fetchAbnormalOrders: vi.fn(),
  closeAbnormalOrder: vi.fn()
}))

import { closeAbnormalOrder, fetchAbnormalOrders, fetchAdminOrders } from '@/api/trade'

const order = {
  pay_no: 'PAY_001',
  out_trade_no: 'OUT_001',
  mch_no: 'MCH_001',
  app_id: 'APP_001',
  scene: 'NATIVE',
  amount: 12345,
  fee: 62,
  paid_amount: 12345,
  channel_code: 'wxpay',
  source_no: 'SRC_001',
  status: 'SUCCESS',
  channel_status: 'SUCCESS',
  expire_at: null,
  paid_at: null,
  created_at: '2026-12-06T10:00:00+08:00'
}

const abnormal = {
  id: 1,
  pay_no: 'PAY_ABN_001',
  tenant_id: 't_1',
  pool_type: 'UNKNOWN',
  first_seen_at: '2026-12-05T10:00:00+08:00',
  deadline_at: '2026-12-06T10:00:00+08:00',
  query_count: 3,
  last_query_at: '2026-12-06T09:00:00+08:00',
  status: 'RESOLVED',
  handler: null,
  resolution: 'IGNORED',
  reason_code: 'AUTO_TIMEOUT',
  closed_at: null
}

function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-OP-06 TradeOrdersView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    authMock.readonly = false
    vi.mocked(fetchAdminOrders).mockReset()
    vi.mocked(fetchAbnormalOrders).mockReset()
    vi.mocked(closeAbnormalOrder).mockReset()
    vi.mocked(fetchAbnormalOrders).mockResolvedValue(page([]))
  })

  it('渲染交易列表、金额与状态', async () => {
    vi.mocked(fetchAdminOrders).mockResolvedValue(page([order]))
    const wrapper = mount(TradeOrdersView)
    await flushPromises()
    expect(wrapper.text()).toContain('PAY_001')
    expect(wrapper.text()).toContain('123.45')
    expect(wrapper.text()).toContain('支付成功')
  })

  it('空态与错误态文案可读', async () => {
    vi.mocked(fetchAdminOrders).mockResolvedValue(page([]))
    const empty = mount(TradeOrdersView)
    await flushPromises()
    expect(empty.text()).toContain('今日暂无交易')

    vi.mocked(fetchAdminOrders).mockRejectedValue(new Error('查询失败'))
    const failed = mount(TradeOrdersView)
    await flushPromises()
    expect(failed.text()).toContain('查询失败')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchAdminOrders).mockResolvedValue(page([order]))
    const wrapper = mount(TradeOrdersView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })

  it('租户 ID 填写后显示详情/关单，权限不足时隐藏关单', async () => {
    vi.mocked(fetchAdminOrders).mockResolvedValue(page([{ ...order, status: 'PAYING' }]))
    const wrapper = mount(TradeOrdersView)
    await flushPromises()
    await wrapper.find('input').setValue('t_1')
    expect(wrapper.findAll('button').map((button) => button.text())).toContain('关单')

    authMock.can.mockImplementation((code: string) => code !== 'trade.order.close')
    const limited = mount(TradeOrdersView)
    await flushPromises()
    await limited.find('input').setValue('t_1')
    expect(limited.findAll('button').map((button) => button.text())).not.toContain('关单')
  })

  it('分页事件请求下一页', async () => {
    vi.mocked(fetchAdminOrders).mockResolvedValue(page([order], 50))
    const wrapper = mount(TradeOrdersView)
    await flushPromises()
    // 页脚已抽为 `PayTablePager`，类名改为 `footer__next`；行为不变。
    await wrapper.find('button.footer__next').trigger('click')
    await flushPromises()
    expect(vi.mocked(fetchAdminOrders).mock.calls.at(-1)?.[0]).toMatchObject({
      page: 2,
      page_size: 20
    })
  })

  it('展示异常单池，仅 RESOLVED 显示关闭入口', async () => {
    vi.mocked(fetchAdminOrders).mockResolvedValue(page([]))
    vi.mocked(fetchAbnormalOrders).mockResolvedValue(
      page([abnormal, { ...abnormal, pay_no: 'PAY_ABN_002', status: 'OPEN' }])
    )
    const wrapper = mount(TradeOrdersView)
    await flushPromises()
    expect(wrapper.text()).toContain('PAY_ABN_001')
    const closeButtons = wrapper
      .findAll('button')
      .filter((button) => button.text() === '关闭异常单')
    expect(closeButtons).toHaveLength(1)
  })

  it('关闭异常单需要处理结论并带幂等键', async () => {
    vi.mocked(fetchAdminOrders).mockResolvedValue(page([]))
    vi.mocked(fetchAbnormalOrders).mockResolvedValue(page([abnormal]))
    vi.mocked(closeAbnormalOrder).mockResolvedValue(abnormal)
    vi.spyOn(window, 'prompt').mockReturnValueOnce('已人工核实').mockReturnValueOnce('MANUAL_FIX')
    const wrapper = mount(TradeOrdersView)
    await flushPromises()
    const closeButton = wrapper.findAll('button').find((button) => button.text() === '关闭异常单')
    await closeButton?.trigger('click')
    await flushPromises()

    expect(vi.mocked(closeAbnormalOrder)).toHaveBeenCalledTimes(1)
    const [payload, idempotencyKey] = vi.mocked(closeAbnormalOrder).mock.calls[0] ?? []
    expect(payload).toEqual({
      tenant_id: 't_1',
      pay_no: 'PAY_ABN_001',
      pool_type: 'UNKNOWN',
      resolution: '已人工核实',
      reason_code: 'MANUAL_FIX'
    })
    expect(String(idempotencyKey)).toMatch(/^idem_/)
  })

  it('空处理结论不调用关闭接口', async () => {
    vi.mocked(fetchAdminOrders).mockResolvedValue(page([]))
    vi.mocked(fetchAbnormalOrders).mockResolvedValue(page([abnormal]))
    vi.spyOn(window, 'prompt').mockReturnValueOnce('   ')
    const wrapper = mount(TradeOrdersView)
    await flushPromises()
    const closeButton = wrapper.findAll('button').find((button) => button.text() === '关闭异常单')
    await closeButton?.trigger('click')
    await flushPromises()
    expect(vi.mocked(closeAbnormalOrder)).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('处理结论不能为空')
  })

  it('只读态与无权限时隐藏异常单入口', async () => {
    vi.mocked(fetchAdminOrders).mockResolvedValue(page([]))
    vi.mocked(fetchAbnormalOrders).mockResolvedValue(page([abnormal]))
    authMock.readonly = true
    const readonlyWrapper = mount(TradeOrdersView)
    await flushPromises()
    expect(readonlyWrapper.findAll('button').map((button) => button.text())).not.toContain(
      '关闭异常单'
    )

    authMock.readonly = false
    authMock.can.mockImplementation((code: string) => code !== 'trade.abnormal.read')
    vi.mocked(fetchAbnormalOrders).mockClear()
    const hidden = mount(TradeOrdersView)
    await flushPromises()
    expect(hidden.text()).not.toContain('异常单池')
    expect(vi.mocked(fetchAbnormalOrders)).not.toHaveBeenCalled()
  })
})
