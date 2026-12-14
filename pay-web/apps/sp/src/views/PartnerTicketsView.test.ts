import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import PartnerTicketsView from './PartnerTicketsView.vue'

const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/partner', () => ({
  fetchPartnerTickets: vi.fn(),
  fetchPartnerTicketDetail: vi.fn(),
  createPartnerTicket: vi.fn(),
  replyPartnerTicket: vi.fn()
}))

import { createPartnerTicket, fetchPartnerTickets } from '@/api/partner'

const ticket = {
  ticket_no: 'TK_001',
  ticket_type: 'CONSULT',
  priority: 'NORMAL',
  source: 'PARTNER',
  subject: '无法登录',
  status: 'OPEN',
  assignee: null,
  first_resp_at: null,
  resolved_at: null,
  sla_ok: null,
  first_resp_deadline: '2026-12-06T12:00:00+08:00'
}

describe('P-SP-09 PartnerTicketsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    authMock.readonly = false
    vi.mocked(fetchPartnerTickets).mockReset()
    vi.mocked(createPartnerTicket).mockReset()
  })

  it('渲染工单列表', async () => {
    vi.mocked(fetchPartnerTickets).mockResolvedValue([ticket])
    const wrapper = mount(PartnerTicketsView)
    await flushPromises()
    expect(wrapper.text()).toContain('TK_001')
    expect(wrapper.text()).toContain('无法登录')
    expect(wrapper.text()).toContain('待受理')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchPartnerTickets).mockResolvedValue([])
    const empty = mount(PartnerTicketsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无工单')

    vi.mocked(fetchPartnerTickets).mockRejectedValue(new Error('工单查询失败'))
    const failed = mount(PartnerTicketsView)
    await flushPromises()
    expect(failed.text()).toContain('工单查询失败')
  })

  it('无主权限时显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchPartnerTickets).mockResolvedValue([ticket])
    const wrapper = mount(PartnerTicketsView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
    expect(wrapper.findAll('table')).toHaveLength(0)
  })

  it('新建工单调用写接口', async () => {
    vi.mocked(fetchPartnerTickets).mockResolvedValue([])
    vi.mocked(createPartnerTicket).mockResolvedValue(ticket)
    const wrapper = mount(PartnerTicketsView)
    await flushPromises()
    const open = wrapper.findAll('button').find((button) => button.text() === '新建工单')
    await open?.trigger('click')
    await wrapper.find('.create-form input').setValue('新工单')
    await wrapper.find('.create-form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(createPartnerTicket)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(createPartnerTicket).mock.calls[0]?.[0]).toMatchObject({
      subject: '新工单'
    })
  })

  it('只读态隐藏新建入口', async () => {
    authMock.readonly = true
    vi.mocked(fetchPartnerTickets).mockResolvedValue([ticket])
    const wrapper = mount(PartnerTicketsView)
    await flushPromises()
    expect(wrapper.findAll('button').map((button) => button.text())).not.toContain('新建工单')
  })
})
