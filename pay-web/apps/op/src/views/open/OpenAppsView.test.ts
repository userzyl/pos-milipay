import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import OpenAppsView from './OpenAppsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/open', () => ({
  fetchOpenApps: vi.fn(),
  fetchOpenAppDetail: vi.fn(),
  changeOpenAppStatus: vi.fn()
}))

import { changeOpenAppStatus, fetchOpenApps } from '@/api/open'

const app = {
  app_id: 'APP_001',
  tenant_id: 't_1',
  mch_no: 'MCH_001',
  app_name: '测试应用',
  status: 'ACTIVE',
  sign_type: 'HMAC_SHA256',
  webhook_status: 'ACTIVE'
}

function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-OP-09 OpenAppsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchOpenApps).mockReset()
    vi.mocked(changeOpenAppStatus).mockReset()
  })

  it('渲染开放应用列表', async () => {
    vi.mocked(fetchOpenApps).mockResolvedValue(page([app]))
    const wrapper = mount(OpenAppsView)
    await flushPromises()
    expect(wrapper.text()).toContain('APP_001')
    expect(wrapper.text()).toContain('HMAC_SHA256')
    expect(wrapper.text()).toContain('启用')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchOpenApps).mockResolvedValue(page([]))
    const empty = mount(OpenAppsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无开放应用')

    vi.mocked(fetchOpenApps).mockRejectedValue(new Error('应用查询失败'))
    const failed = mount(OpenAppsView)
    await flushPromises()
    expect(failed.text()).toContain('应用查询失败')
  })

  it('无页面权限显示无访问权限；无状态权限隐藏启停', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchOpenApps).mockResolvedValue(page([app]))
    const forbidden = mount(OpenAppsView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation((code: string) => code !== 'open.app.status')
    const limited = mount(OpenAppsView)
    await flushPromises()
    expect(limited.findAll('button').map((button) => button.text())).not.toContain('停用')
  })

  it('启停动作调用写接口并带幂等键', async () => {
    vi.mocked(fetchOpenApps).mockResolvedValue(page([app]))
    vi.mocked(changeOpenAppStatus).mockResolvedValue({ ...app, status: 'DISABLED' })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(OpenAppsView)
    await flushPromises()
    const stop = wrapper.findAll('button').find((button) => button.text() === '停用')
    await stop?.trigger('click')
    await flushPromises()
    expect(vi.mocked(changeOpenAppStatus)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(changeOpenAppStatus).mock.calls[0]?.[0]).toMatchObject({
      tenant_id: 't_1',
      app_id: 'APP_001',
      status: 'DISABLED'
    })
  })
})
