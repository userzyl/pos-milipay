import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import MchAppsView from './MchAppsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/mch', () => ({
  fetchMchApps: vi.fn(),
  saveMchApp: vi.fn(),
  rotateMchApp: vi.fn(),
  changeMchAppStatus: vi.fn()
}))

import { fetchMchApps, rotateMchApp } from '@/api/mch'

const app = {
  id: 1,
  appId: 'APP_001',
  mchNo: 'MCH_001',
  appName: '测试应用',
  status: 'ACTIVE',
  signType: 'HMAC_SHA256',
  notifyUrl: 'https://example.com/notify',
  secretTail: 'abcd'
}

describe('P-MC-09 MchAppsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchMchApps).mockReset()
    vi.mocked(rotateMchApp).mockReset()
  })

  it('渲染应用列表与密钥末 4 位', async () => {
    vi.mocked(fetchMchApps).mockResolvedValue([app])
    const wrapper = mount(MchAppsView)
    await flushPromises()
    expect(wrapper.text()).toContain('APP_001')
    expect(wrapper.text()).toContain('abcd')
    expect(wrapper.text()).not.toContain('app_secret')
  })

  it('空态、错误态与权限', async () => {
    vi.mocked(fetchMchApps).mockResolvedValue([])
    const empty = mount(MchAppsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无应用')

    vi.mocked(fetchMchApps).mockRejectedValue(new Error('应用失败'))
    const failed = mount(MchAppsView)
    await flushPromises()
    expect(failed.text()).toContain('应用失败')

    authMock.can.mockReturnValue(false)
    const forbidden = mount(MchAppsView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')
  })

  it('轮换密钥只展示末 4 位', async () => {
    vi.mocked(fetchMchApps).mockResolvedValue([app])
    vi.mocked(rotateMchApp).mockResolvedValue({ ...app, secretTail: 'wxyz' })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(MchAppsView)
    await flushPromises()
    const rotate = wrapper.findAll('button').find((button) => button.text() === '轮换')
    await rotate?.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('wxyz')
  })
})
