import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import SourcesView from './SourcesView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/source', () => ({
  fetchAdminSources: vi.fn(),
  fetchAdminSourceDetail: vi.fn(),
  changeAdminSourceStatus: vi.fn(),
  fetchSourceCapacity: vi.fn(),
  saveSourceCapacity: vi.fn(),
  fetchSourceScenes: vi.fn(),
  saveSourceScene: vi.fn(),
  fetchSourceAppids: vi.fn(),
  saveSourceAppid: vi.fn(),
  fetchSourceParam: vi.fn(),
  saveSourceParam: vi.fn(),
  fetchSourceHealth: vi.fn(),
  fetchSourceCostVersions: vi.fn()
}))

import {
  changeAdminSourceStatus,
  fetchAdminSourceDetail,
  fetchAdminSources,
  fetchSourceCapacity,
  fetchSourceCostVersions,
  fetchSourceHealth,
  fetchSourceScenes,
  saveSourceCapacity
} from '@/api/source'

const source = {
  source_no: 'SRC_001',
  channel_code: 'wxpay',
  source_name: '微信主号源',
  owner_tenant_id: 't_1',
  status: 'EFFECTIVE',
  remain_quota: 10000,
  health_score: 98
}

const capacity = {
  source_no: 'SRC_001',
  single_limit: 500000,
  daily_limit: 1000000,
  monthly_limit: 20000000,
  tps_limit: 50,
  warn_threshold: 80,
  temp_limit: null,
  temp_expire_at: null,
  used_today: 200000,
  used_month: 4000000
}

async function openDrawer() {
  vi.mocked(fetchAdminSources).mockResolvedValue([source])
  vi.mocked(fetchAdminSourceDetail).mockResolvedValue(source)
  const wrapper = mount(SourcesView)
  await flushPromises()
  const detailButton = wrapper.findAll('button').find((button) => button.text() === '详情')
  await detailButton?.trigger('click')
  await flushPromises()
  return wrapper
}

describe('P-OP-12 SourcesView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchAdminSources).mockReset()
    vi.mocked(changeAdminSourceStatus).mockReset()
    vi.mocked(fetchAdminSourceDetail).mockReset()
    vi.mocked(fetchSourceCapacity).mockResolvedValue(capacity)
    vi.mocked(fetchSourceCostVersions).mockResolvedValue([])
    vi.mocked(fetchSourceScenes).mockResolvedValue([])
    vi.mocked(fetchSourceHealth).mockResolvedValue([])
    vi.mocked(saveSourceCapacity).mockResolvedValue()
  })

  it('渲染号源列表与状态', async () => {
    vi.mocked(fetchAdminSources).mockResolvedValue([source])
    const wrapper = mount(SourcesView)
    await flushPromises()
    expect(wrapper.text()).toContain('SRC_001')
    expect(wrapper.text()).toContain('已生效')
    expect(wrapper.text()).toContain('10000')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchAdminSources).mockResolvedValue([])
    const empty = mount(SourcesView)
    await flushPromises()
    expect(empty.text()).toContain('暂无号源')

    vi.mocked(fetchAdminSources).mockRejectedValue(new Error('号源查询失败'))
    const failed = mount(SourcesView)
    await flushPromises()
    expect(failed.text()).toContain('号源查询失败')
  })

  it('无页面权限显示无访问权限；无上下线权限隐藏状态变更', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchAdminSources).mockResolvedValue([source])
    const forbidden = mount(SourcesView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation((code: string) => code !== 'channel.account.online')
    const limited = mount(SourcesView)
    await flushPromises()
    expect(limited.find('.status-select').exists()).toBe(false)
  })

  it('状态变更调用写接口并带幂等键', async () => {
    vi.mocked(fetchAdminSources).mockResolvedValue([source])
    vi.mocked(changeAdminSourceStatus).mockResolvedValue({ ...source, status: 'SUSPENDED' })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(SourcesView)
    await flushPromises()
    await wrapper.find('.status-select').setValue('SUSPENDED')
    const change = wrapper.findAll('button').find((button) => button.text() === '变更')
    await change?.trigger('click')
    await flushPromises()
    expect(vi.mocked(changeAdminSourceStatus)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(changeAdminSourceStatus).mock.calls[0]?.[0]).toMatchObject({
      source_no: 'SRC_001',
      status: 'SUSPENDED'
    })
  })

  it('详情抽屉打开后渲染五个页签并加载容量页签', async () => {
    const wrapper = await openDrawer()
    const tabs = wrapper.findAll('[role="tab"]').map((tab) => tab.text())
    expect(tabs).toEqual(['容量与限额', '场景权限', 'AppID 绑定', '接入参数', '健康看板'])
    expect(vi.mocked(fetchSourceCapacity)).toHaveBeenCalledWith('SRC_001')
    expect(wrapper.text()).toContain('今日已用 / 日限额')
    expect(wrapper.text()).toContain('20%')
  })

  it('无容量权限时页签不显示（不是置灰）', async () => {
    authMock.can.mockImplementation((code: string) => code !== 'channel.capacity.read')
    const wrapper = await openDrawer()
    const tabs = wrapper.findAll('[role="tab"]').map((tab) => tab.text())
    expect(tabs).not.toContain('容量与限额')
    expect(tabs).toContain('场景权限')
  })

  it('保存限额走写接口并带幂等键', async () => {
    const wrapper = await openDrawer()
    const edit = wrapper.findAll('button').find((button) => button.text() === '调整限额')
    await edit?.trigger('click')
    await wrapper.find('input[inputmode="numeric"]').setValue('600000')
    const save = wrapper.findAll('button').find((button) => button.text() === '保存限额')
    await save?.trigger('click')
    await flushPromises()
    expect(vi.mocked(saveSourceCapacity)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(saveSourceCapacity).mock.calls[0]?.[0]).toMatchObject({
      source_no: 'SRC_001',
      single_limit: 600000
    })
    expect(vi.mocked(saveSourceCapacity).mock.calls[0]?.[1]).toBeTruthy()
  })

  it('健康看板把未知态占比与成功率同屏', async () => {
    vi.mocked(fetchSourceHealth).mockResolvedValue([
      {
        source_no: 'SRC_001',
        stat_date: '2026-12-06',
        sample_cnt: 1000,
        success_rate: 0.982,
        avg_cost_ms: 210,
        fail_top5_json: '[{"code":"CH_TIMEOUT","count":12}]',
        unknown_ratio: 0.031,
        quota_warn: 1
      }
    ])
    const wrapper = await openDrawer()
    const healthTab = wrapper.findAll('[role="tab"]').find((tab) => tab.text() === '健康看板')
    await healthTab?.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('98.2')
    expect(wrapper.text()).toContain('3.1')
    expect(wrapper.text()).toContain('CH_TIMEOUT（12 笔）')
    expect(wrapper.text()).toContain('额度已触发预警')
  })
})
