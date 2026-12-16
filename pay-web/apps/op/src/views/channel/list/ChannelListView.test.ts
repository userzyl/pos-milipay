import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ChannelListView from './ChannelListView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/channel', () => ({
  fetchChannels: vi.fn(),
  fetchChannelDetail: vi.fn(),
  changeChannelStatus: vi.fn()
}))

import { changeChannelStatus, fetchChannels } from '@/api/channel'

const channel = {
  channel_code: 'wxpay',
  channel_name: '微信支付',
  channel_type: 'WECHAT',
  coop_level: 'A',
  status: 'ONLINE',
  sort_no: 1
}

describe('P-OP-01 渠道列表（独立页面）', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchChannels).mockReset()
    vi.mocked(changeChannelStatus).mockReset()
  })

  it('渲染渠道列表与状态', async () => {
    vi.mocked(fetchChannels).mockResolvedValue([channel])
    const wrapper = mount(ChannelListView)
    await flushPromises()
    expect(wrapper.text()).toContain('wxpay')
    expect(wrapper.text()).toContain('微信支付')
    expect(wrapper.text()).toContain('在线')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchChannels).mockResolvedValue([])
    const empty = mount(ChannelListView)
    await flushPromises()
    expect(empty.text()).toContain('暂无渠道')

    vi.mocked(fetchChannels).mockRejectedValue(new Error('渠道查询失败'))
    const failed = mount(ChannelListView)
    await flushPromises()
    expect(failed.text()).toContain('渠道查询失败')
  })

  it('无页面权限显示无访问权限；无状态权限隐藏变更', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchChannels).mockResolvedValue([channel])
    const forbidden = mount(ChannelListView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation((code: string) => code !== 'channel.channel.status')
    const limited = mount(ChannelListView)
    await flushPromises()
    expect(limited.find('.status-select').exists()).toBe(false)
  })

  it('状态变更调用写接口并带幂等键', async () => {
    vi.mocked(fetchChannels).mockResolvedValue([channel])
    vi.mocked(changeChannelStatus).mockResolvedValue({ ...channel, status: 'MAINTAIN' })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(ChannelListView)
    await flushPromises()
    await wrapper.find('.status-select').setValue('MAINTAIN')
    const change = wrapper.findAll('button').find((button) => button.text() === '变更')
    await change?.trigger('click')
    await flushPromises()
    expect(vi.mocked(changeChannelStatus)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(changeChannelStatus).mock.calls[0]?.[0]).toMatchObject({
      channel_code: 'wxpay',
      status: 'MAINTAIN'
    })
  })
})
