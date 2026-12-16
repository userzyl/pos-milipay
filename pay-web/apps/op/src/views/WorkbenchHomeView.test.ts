import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import WorkbenchHomeView from './WorkbenchHomeView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

const pushMock = vi.fn()
vi.mock('vue-router', () => ({ useRouter: () => ({ push: pushMock }) }))

vi.mock('@/api/workbench', () => ({ fetchWorkbench: vi.fn() }))

import { fetchWorkbench } from '@/api/workbench'
import type { WorkbenchSnapshot } from '@/api/workbench'

const snapshot: WorkbenchSnapshot = {
  generated_at: '2026-12-08T17:30:00+08:00',
  kpi: [
    { key: 'today_amount', label: '今日交易额', value: '4,213.90', unit: '元', hint: '成功 7 笔', tone: 'neutral' },
    { key: 'success_count', label: '成功笔数', value: '7', unit: '笔', hint: '今日累计下单 12 笔', tone: 'up' },
    { key: 'pending_settle', label: '待结算', value: '21,724.53', unit: '元', hint: '2 张待确认', tone: 'neutral' },
    { key: 'in_transit', label: '在途', value: '164.00', unit: '元', hint: '3 笔需查单', tone: 'warn' }
  ],
  chain: [
    {
      node_no: 1,
      name: '租户开通',
      state: 'healthy',
      metric: '5 家主体',
      detail: '均在有效期内',
      target_path: '/admin/saas/tenants',
      target_label: '租户生命周期'
    },
    {
      node_no: 6,
      name: '渠道回调',
      state: 'error',
      metric: '1 笔未收到回执',
      detail: 'P20261208170006 已受理未回执',
      target_path: '/admin/trade/orders',
      target_label: '交易流水'
    }
  ],
  todos: [
    {
      key: 'apply',
      label: '商户进件待审核',
      count: 1,
      permission: 'merchant.apply.review',
      path: '/admin/mch',
      hint: '审核只受理资料'
    },
    {
      key: 'approval',
      label: '审批单待处理',
      count: 2,
      permission: 'gov.approval.read',
      path: '/admin/govern',
      hint: '审批通过 ≠ 已执行'
    }
  ],
  exceptions: [
    {
      no: 'P20261208170006',
      kind: 'payment',
      status_code: 'UNKNOWN',
      state: 'unknown',
      title: '李四奶茶店 · WXPAY 已受理未回执',
      amount_display: '68.00',
      occurred_at: '2026-12-08T16:28:00+08:00',
      owner: '待分配',
      path: '/admin/trade/orders'
    },
    {
      no: 'P20261208170005',
      kind: 'payment',
      status_code: 'FAILED',
      state: 'failed',
      title: '某物业公司 · 渠道明确返回失败',
      amount_display: '12,000.00',
      occurred_at: '2026-12-08T16:42:00+08:00',
      owner: '渠道运营',
      path: '/admin/trade/orders'
    }
  ],
  channel_split: [
    { channel_code: 'WXPAY', channel_name: '微信支付', count: 4, amount_display: '758.00', unknown_count: 2 }
  ]
}

describe('工作台（九节点主链路看板）', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    pushMock.mockReset()
    vi.mocked(fetchWorkbench).mockReset()
  })

  it('渲染 KPI、九节点、待办、渠道分布与最近异常', async () => {
    vi.mocked(fetchWorkbench).mockResolvedValue(snapshot)
    const wrapper = mount(WorkbenchHomeView)
    await flushPromises()

    expect(wrapper.text()).toContain('今日交易额')
    expect(wrapper.text()).toContain('4,213.90')
    expect(wrapper.text()).toContain('租户开通')
    expect(wrapper.text()).toContain('渠道回调')
    expect(wrapper.text()).toContain('商户进件待审核')
    expect(wrapper.text()).toContain('微信支付')
    expect(wrapper.text()).toContain('渠道成功率')
    expect(wrapper.text()).toContain('待办分布')
    expect(wrapper.find('.exc').exists()).toBe(true)
  })

  it('九节点标出异常环并把最紧的一环顶到前面', async () => {
    vi.mocked(fetchWorkbench).mockResolvedValue(snapshot)
    const wrapper = mount(WorkbenchHomeView)
    await flushPromises()

    expect(wrapper.text()).toContain('1 环异常')
    expect(wrapper.find('.rail__breakpoint').text()).toContain('渠道回调')
  })

  it('待办按权限做减法：无权限项整条不出现', async () => {
    authMock.can.mockImplementation((code: string) => code !== 'gov.approval.read')
    vi.mocked(fetchWorkbench).mockResolvedValue(snapshot)
    const wrapper = mount(WorkbenchHomeView)
    await flushPromises()

    expect(wrapper.text()).toContain('商户进件待审核')
    expect(wrapper.text()).not.toContain('审批单待处理')
  })

  it('未知态显示"处理中"且排在失败之前', async () => {
    vi.mocked(fetchWorkbench).mockResolvedValue(snapshot)
    const wrapper = mount(WorkbenchHomeView)
    await flushPromises()

    // 默认视图只显示处理中，避免"失败数"把未知态挤到看不见的地方
    const unknowns = wrapper.findAll('.exc__item')
    expect(unknowns.length).toBe(1)
    expect(unknowns[0]?.text()).toContain('处理中')
    // 未知态渲染上下文不得出现"失败"（G2）
    expect(unknowns[0]?.text()).not.toContain('失败')

    // 切到全部：服务端已排好序，处理中仍在失败之前；页面不重排
    const allTab = wrapper.findAll('.exc__tab').find((tab) => tab.text().includes('全部'))
    await allTab?.trigger('click')
    const rows = wrapper.findAll('.exc__item')
    expect(rows.length).toBe(2)
    expect(rows[0]?.attributes('data-state')).toBe('unknown')
    expect(rows[1]?.attributes('data-state')).toBe('failed')
  })

  it('点链路节点跳转到对应页面', async () => {
    vi.mocked(fetchWorkbench).mockResolvedValue(snapshot)
    const wrapper = mount(WorkbenchHomeView)
    await flushPromises()

    await wrapper.findAll('.rail__node')[1]?.trigger('click')
    expect(pushMock).toHaveBeenCalledWith('/admin/trade/orders')
  })

  it('错误态带 request_id 且可重试', async () => {
    const failure = Object.assign(new Error('上游超时'), { requestId: 'req_err_1' })
    vi.mocked(fetchWorkbench).mockRejectedValue(failure)
    const wrapper = mount(WorkbenchHomeView)
    await flushPromises()

    expect(wrapper.text()).toContain('request_id：req_err_1')
    expect(wrapper.text()).toContain('重试')
  })

  it('加载中不显示空态', async () => {
    vi.mocked(fetchWorkbench).mockReturnValue(new Promise(() => undefined))
    const wrapper = mount(WorkbenchHomeView)
    await flushPromises()

    expect(wrapper.find('[data-state="loading"]').exists()).toBe(true)
    expect(wrapper.text()).not.toContain('暂无数据')
  })
})
