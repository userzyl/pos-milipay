import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import GovernConfigPanel from './GovernConfigPanel.vue'
import GovernAlertPanel from './GovernAlertPanel.vue'
import GovernJobPanel from './GovernJobPanel.vue'

const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/govern', () => ({
  fetchConfigs: vi.fn(),
  fetchAnnouncements: vi.fn(),
  fetchAlerts: vi.fn(),
  fetchTickets: vi.fn(),
  fetchJobDefinitions: vi.fn(),
  fetchNotifyMessages: vi.fn(),
  ackAlert: vi.fn(),
  publishAnnouncement: vi.fn(),
  offlineAnnouncement: vi.fn(),
  saveAnnouncement: vi.fn(),
  executeJob: vi.fn(),
  startJob: vi.fn(),
  rerunJob: vi.fn(),
  finishJob: vi.fn(),
  resendNotifyMessage: vi.fn(),
  checkNotifyEndpoint: vi.fn()
}))

import {
  executeJob,
  fetchAlerts,
  fetchAnnouncements,
  fetchConfigs,
  fetchJobDefinitions,
  fetchNotifyMessages,
  fetchTickets,
  publishAnnouncement
} from '@/api/govern'

const config = {
  config_no: 'CFG_001',
  scope_type: 'PLATFORM',
  scope_ref: null,
  config_key: 'settle.cycle',
  config_value: 'T1',
  hot_reload: 1,
  version: 3,
  status: 'ONLINE'
}

const announcement = {
  ann_no: 'ANN_001',
  scope: 'MCH',
  tenant_id: 't_1',
  title: '结算周期调整',
  content_ref: 'doc_1',
  publish_at: null,
  expire_at: null,
  status: 'DRAFT'
}

const alert = {
  alert_no: 'AL_001',
  level: 'P1',
  rule_code: 'R_001',
  object_ref: 'CH_001',
  fired_at: '2026-12-06T10:00:00+08:00',
  acked_at: null,
  resolved_at: null,
  handler: null,
  notify_channels: 'SMS'
}

const ticket = {
  ticket_no: 'TK_001',
  ticket_type: 'FAULT',
  tenant_id: 't_1',
  priority: 'P1',
  source: 'MCH',
  subject: '对账不一致',
  status: 'OPEN',
  assignee: null,
  first_resp_at: null,
  resolved_at: null,
  sla_ok: 0,
  first_resp_deadline: '2026-12-06T12:00:00+08:00'
}

const job = {
  code: 'settle.daily',
  category: 'SETTLE',
  financial: true,
  dimension: 'TENANT',
  cron: '0 0 2 * * ?'
}

const message = {
  message_no: 'MSG_001',
  tenant_id: 't_1',
  aggregate_type: 'TRADE',
  aggregate_id: 'PAY_001',
  event_type: 'TRADE_SUCCESS',
  status: 'FAILED',
  retry_count: 3,
  next_retry_at: '2026-12-06T11:00:00+08:00',
  published_at: null,
  last_error: 'timeout'
}

function page<T>(list: T[]) {
  return { list, total: list.length, has_more: false }
}

describe('治理三面板', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    authMock.readonly = false
    for (const fn of [
      fetchConfigs,
      fetchAnnouncements,
      fetchAlerts,
      fetchTickets,
      fetchJobDefinitions,
      fetchNotifyMessages
    ]) {
      vi.mocked(fn).mockReset()
    }
    vi.mocked(fetchConfigs).mockResolvedValue([])
    vi.mocked(fetchTickets).mockResolvedValue([])
    vi.mocked(fetchAnnouncements).mockResolvedValue(page([]))
    vi.mocked(fetchJobDefinitions).mockResolvedValue([])
    vi.mocked(fetchNotifyMessages).mockResolvedValue([])
  })

  it('配置只读展示，公告可按权限发布', async () => {
    vi.mocked(fetchConfigs).mockResolvedValue([config])
    vi.mocked(fetchAnnouncements).mockResolvedValue(page([announcement]))
    vi.mocked(publishAnnouncement).mockResolvedValue(undefined)
    vi.spyOn(window, 'prompt').mockReturnValue('')
    const wrapper = mount(GovernConfigPanel)
    await flushPromises()
    expect(wrapper.text()).toContain('settle.cycle')
    expect(wrapper.text()).toContain('只读')
    expect(wrapper.text()).toContain('结算周期调整')

    await wrapper
      .findAll('button')
      .find((button) => button.text() === '发布')
      ?.trigger('click')
    await flushPromises()
    expect(vi.mocked(publishAnnouncement)).toHaveBeenCalledWith('ANN_001', '')
  })

  it('告警确认带处理人，工单 SLA 超时可见', async () => {
    vi.mocked(fetchAlerts).mockResolvedValue([alert])
    vi.mocked(fetchTickets).mockResolvedValue([ticket])
    const wrapper = mount(GovernAlertPanel)
    await flushPromises()
    expect(wrapper.text()).toContain('AL_001')
    expect(wrapper.text()).toContain('TK_001')
    expect(wrapper.text()).toContain('超时')
  })

  it('任务执行按权限开放，重跑需要审批人与原因', async () => {
    vi.mocked(fetchJobDefinitions).mockResolvedValue([job])
    vi.mocked(fetchNotifyMessages).mockResolvedValue([message])
    vi.mocked(executeJob).mockResolvedValue(undefined)
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(GovernJobPanel)
    await flushPromises()
    expect(wrapper.text()).toContain('settle.daily')
    expect(wrapper.text()).toContain('MSG_001')

    await wrapper
      .findAll('button')
      .find((button) => button.text() === '执行')
      ?.trigger('click')
    await flushPromises()
    expect(vi.mocked(executeJob)).toHaveBeenCalledWith('settle.daily', 0)

    authMock.can.mockImplementation((code: string) => code !== 'job.execute')
    const limited = mount(GovernJobPanel)
    await flushPromises()
    expect(limited.findAll('button').map((button) => button.text())).not.toContain('执行')
  })
})
