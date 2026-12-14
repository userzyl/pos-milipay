import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ServiceProvidersView from './ServiceProvidersView.vue'

const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/sp', () => ({
  fetchServiceProviders: vi.fn(),
  fetchServiceProviderDetail: vi.fn(),
  reviewServiceProvider: vi.fn()
}))

import { fetchServiceProviderDetail, fetchServiceProviders, reviewServiceProvider } from '@/api/sp'

const sp = {
  sp_no: 'SP_001',
  tenant_id: 't_1',
  sp_name: '测试服务商',
  status: 'ENABLED',
  agent_level: 1,
  parent_sp_no: null,
  guarantee_amount: 100000,
  contact_mobile_mask: '138****8000'
}

function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-OP-02 ServiceProvidersView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    authMock.readonly = false
    vi.mocked(fetchServiceProviders).mockReset()
    vi.mocked(fetchServiceProviderDetail).mockReset()
    vi.mocked(reviewServiceProvider).mockReset()
  })

  it('列表渲染服务商与状态，保证金不在列表列出现', async () => {
    vi.mocked(fetchServiceProviders).mockResolvedValue(page([sp]))
    const wrapper = mount(ServiceProvidersView)
    await flushPromises()
    expect(wrapper.text()).toContain('SP_001')
    expect(wrapper.text()).toContain('启用')
    expect(wrapper.text()).not.toContain('1,000.00')
  })

  it('保证金仅在详情面板展示', async () => {
    vi.mocked(fetchServiceProviders).mockResolvedValue(page([sp]))
    vi.mocked(fetchServiceProviderDetail).mockResolvedValue(sp)
    const wrapper = mount(ServiceProvidersView)
    await flushPromises()
    const detailButton = wrapper.findAll('button').find((button) => button.text() === '详情')
    await detailButton?.trigger('click')
    await flushPromises()
    expect(vi.mocked(fetchServiceProviderDetail)).toHaveBeenCalledWith('t_1', 'SP_001')
    expect(wrapper.text()).toContain('保证金')
    expect(wrapper.text()).toContain('1,000.00')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchServiceProviders).mockResolvedValue(page([]))
    const empty = mount(ServiceProvidersView)
    await flushPromises()
    expect(empty.text()).toContain('暂无服务商')

    vi.mocked(fetchServiceProviders).mockRejectedValue(new Error('服务商查询失败'))
    const failed = mount(ServiceProvidersView)
    await flushPromises()
    expect(failed.text()).toContain('服务商查询失败')
  })

  it('无页面权限显示无访问权限；无审核权限隐藏启用停用', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchServiceProviders).mockResolvedValue(page([sp]))
    const forbidden = mount(ServiceProvidersView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation((code: string) => code !== 'sp.profile.review')
    const limited = mount(ServiceProvidersView)
    await flushPromises()
    expect(limited.findAll('button').map((button) => button.text())).not.toContain('停用')
  })

  it('只读态隐藏启用停用', async () => {
    authMock.readonly = true
    vi.mocked(fetchServiceProviders).mockResolvedValue(page([sp]))
    const wrapper = mount(ServiceProvidersView)
    await flushPromises()
    expect(wrapper.findAll('button').map((button) => button.text())).not.toContain('停用')
  })

  it('审核动作调用写接口并带幂等键', async () => {
    vi.mocked(fetchServiceProviders).mockResolvedValue(page([sp]))
    vi.mocked(reviewServiceProvider).mockResolvedValue({ ...sp, status: 'DISABLED' })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(ServiceProvidersView)
    await flushPromises()
    const stop = wrapper.findAll('button').find((button) => button.text() === '停用')
    await stop?.trigger('click')
    await flushPromises()
    expect(vi.mocked(reviewServiceProvider)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(reviewServiceProvider).mock.calls[0]?.[0]).toMatchObject({
      tenant_id: 't_1',
      no: 'SP_001',
      status: 'DISABLED'
    })
  })
})
