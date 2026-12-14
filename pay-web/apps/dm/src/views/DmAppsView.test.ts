import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DmAppsView from './DmAppsView.vue'

const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/dm', () => ({
  fetchDmApps: vi.fn(),
  createDmApp: vi.fn(),
  rotateDmApp: vi.fn()
}))

import { createDmApp, fetchDmApps, rotateDmApp } from '@/api/dm'

const app = {
  app_id: 'APP_DM_001',
  app_name: '直连应用',
  notify_url: 'https://example.com/notify',
  ip_whitelist: '["1.1.1.1"]',
  scene_codes: '["NATIVE"]',
  status: 'ACTIVE',
  sign_type: 'HMAC_SHA256',
  mch_no: 'DM_001'
}

describe('P-DM-04 DmAppsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    authMock.readonly = false
    vi.mocked(fetchDmApps).mockReset()
    vi.mocked(createDmApp).mockReset()
    vi.mocked(rotateDmApp).mockReset()
  })

  it('渲染应用列表，不显示明文密钥', async () => {
    vi.mocked(fetchDmApps).mockResolvedValue([app])
    const wrapper = mount(DmAppsView)
    await flushPromises()
    expect(wrapper.text()).toContain('APP_DM_001')
    expect(wrapper.text()).toContain('HMAC_SHA256')
    expect(wrapper.text()).not.toContain('app_secret')
  })

  it('创建应用只展示密钥末 4 位', async () => {
    vi.mocked(fetchDmApps).mockResolvedValue([])
    vi.mocked(createDmApp).mockResolvedValue({ app_id: 'APP_NEW', secret_tail: 'abcd' })
    const wrapper = mount(DmAppsView)
    await flushPromises()
    const open = wrapper.findAll('button').find((button) => button.text() === '创建应用')
    await open?.trigger('click')
    const inputs = wrapper.findAll('.app-form input')
    await inputs.at(0)?.setValue('APP_NEW')
    await inputs.at(1)?.setValue('新应用')
    await inputs.at(2)?.setValue('https://example.com/notify')
    await inputs.at(3)?.setValue('NATIVE')
    await inputs.at(4)?.setValue('1.1.1.1')
    await wrapper.find('.app-form').trigger('submit')
    await flushPromises()
    expect(wrapper.text()).toContain('abcd')
    expect(wrapper.text()).not.toContain('app_secret')
  })

  it('无主权限时显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchDmApps).mockResolvedValue([app])
    const wrapper = mount(DmAppsView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
    expect(wrapper.findAll('table')).toHaveLength(0)
  })

  it('轮换密钥只展示末 4 位', async () => {
    vi.mocked(fetchDmApps).mockResolvedValue([app])
    vi.mocked(rotateDmApp).mockResolvedValue({ app_id: 'APP_DM_001', secret_tail: 'wxyz' })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(DmAppsView)
    await flushPromises()
    const rotate = wrapper.findAll('button').find((button) => button.text() === '轮换密钥')
    await rotate?.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('wxyz')
  })

  it('只读态隐藏创建与轮换入口', async () => {
    authMock.readonly = true
    vi.mocked(fetchDmApps).mockResolvedValue([app])
    const wrapper = mount(DmAppsView)
    await flushPromises()
    const labels = wrapper.findAll('button').map((button) => button.text())
    expect(labels).not.toContain('创建应用')
    expect(labels).not.toContain('轮换密钥')
  })
})
