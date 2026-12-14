import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import AppConfigPanel from './AppConfigPanel.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/mch', () => ({ saveMchApp: vi.fn() }))

import { saveMchApp } from '@/api/mch'

const app = {
  id: 1,
  appId: 'APP_001',
  mchNo: 'MCH_001',
  appName: '测试应用',
  status: 'ACTIVE',
  signType: 'HMAC_SHA256',
  notifyUrl: '',
  secretTail: 'abcd'
}

function submitButton(wrapper: ReturnType<typeof mount>) {
  return wrapper.findAll('button').find((button) => button.text().includes('保存'))
}

describe('P-MC-09 对接配置硬规则', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(saveMchApp).mockReset()
  })

  it('IP 白名单为空即拒绝：保存按钮禁用并给提示', async () => {
    const wrapper = mount(AppConfigPanel, { props: { apps: [app] } })
    await flushPromises()
    expect(wrapper.text()).toContain('为空即拒绝')
    expect(submitButton(wrapper)?.attributes('disabled')).toBeDefined()
  })

  it('回调非 HTTPS 或指向内网时拒绝保存', async () => {
    const wrapper = mount(AppConfigPanel, { props: { apps: [app] } })
    await wrapper.find('textarea').setValue('203.0.113.8')
    await wrapper
      .find('input[placeholder="https://你的域名/notify"]')
      .setValue('http://example.com/n')
    expect(wrapper.text()).toContain('回调地址必须是 HTTPS')
    expect(submitButton(wrapper)?.attributes('disabled')).toBeDefined()

    await wrapper
      .find('input[placeholder="https://你的域名/notify"]')
      .setValue('https://localhost/n')
    expect(wrapper.text()).toContain('内网或本机')
    expect(submitButton(wrapper)?.attributes('disabled')).toBeDefined()
  })

  it('合法配置保存时把白名单归一成逗号分隔', async () => {
    vi.mocked(saveMchApp).mockResolvedValue({} as never)
    const wrapper = mount(AppConfigPanel, { props: { apps: [app] } })
    await wrapper.find('textarea').setValue('203.0.113.8\n203.0.113.0/24')
    await wrapper
      .find('input[placeholder="https://你的域名/notify"]')
      .setValue('https://open.example.com/notify')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(saveMchApp).mock.calls[0]?.[0]).toMatchObject({
      appId: 'APP_001',
      notifyUrl: 'https://open.example.com/notify',
      ipWhitelist: '203.0.113.8,203.0.113.0/24'
    })
  })
})
