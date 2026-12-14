import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import MchTicketsView from './MchTicketsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/mch', () => ({
  fetchMchTickets: vi.fn(),
  fetchMchTicketDetail: vi.fn(),
  createMchTicket: vi.fn(),
  replyMchTicket: vi.fn()
}))

import { createMchTicket, fetchMchTickets } from '@/api/mch'

const ticket = {
  ticket_no: 'TK_001',
  ticket_type: 'CONSULT',
  priority: 'NORMAL',
  source: 'MERCHANT',
  subject: '无法登录',
  status: 'OPEN',
  assignee: null,
  first_resp_at: null,
  resolved_at: null,
  sla_ok: null,
  first_resp_deadline: '2026-12-06T12:00:00+08:00'
}

describe('P-MC-11 MchTicketsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchMchTickets).mockReset()
    vi.mocked(createMchTicket).mockReset()
  })

  it('渲染工单列表（MCH 权限码）', async () => {
    authMock.can.mockImplementation((code: string) => code.startsWith('mch.ticket.'))
    vi.mocked(fetchMchTickets).mockResolvedValue([ticket])
    const wrapper = mount(MchTicketsView)
    await flushPromises()
    expect(wrapper.text()).toContain('TK_001')
    expect(wrapper.text()).toContain('无法登录')
    expect(wrapper.text()).toContain('待受理')
    expect(wrapper.text()).toContain('本商户工单')
  })

  it('空态、错误态与权限', async () => {
    vi.mocked(fetchMchTickets).mockResolvedValue([])
    const empty = mount(MchTicketsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无工单')

    vi.mocked(fetchMchTickets).mockRejectedValue(new Error('工单失败'))
    const failed = mount(MchTicketsView)
    await flushPromises()
    expect(failed.text()).toContain('工单失败')

    authMock.can.mockReturnValue(false)
    const forbidden = mount(MchTicketsView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')
  })

  it('新建工单调用写接口', async () => {
    vi.mocked(fetchMchTickets).mockResolvedValue([])
    vi.mocked(createMchTicket).mockResolvedValue(ticket)
    const wrapper = mount(MchTicketsView)
    await flushPromises()
    const open = wrapper.findAll('button').find((button) => button.text() === '新建工单')
    await open?.trigger('click')
    await wrapper.find('.create-form input').setValue('新工单')
    await wrapper.find('.create-form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(createMchTicket)).toHaveBeenCalledTimes(1)
  })
})
