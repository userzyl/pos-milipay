import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import LoginView from './LoginView.vue'

describe('LoginView', () => {
  it('必填项为空时不提交并提示', async () => {
    const wrapper = mount(LoginView, { props: { title: '平台运营登录' } })
    await wrapper.find('form').trigger('submit')
    expect(wrapper.text()).toContain('请填写租户编码、账号和密码')
    expect(wrapper.emitted('submit')).toBeUndefined()
  })

  it('填写完整后提交 snake_case 载荷', async () => {
    const wrapper = mount(LoginView, { props: { title: '平台运营登录', tenantCode: '0' } })
    const inputs = wrapper.findAll('input')
    await inputs.at(1)?.setValue('admin')
    await inputs.at(2)?.setValue('secret')
    await wrapper.find('form').trigger('submit')

    expect(wrapper.emitted('submit')?.[0]).toEqual([
      { tenant_code: '0', account: 'admin', password: 'secret' }
    ])
  })

  it('展示外部错误与加载态', () => {
    const wrapper = mount(LoginView, {
      props: { title: '登录', loading: true, error: '账号或密码错误' }
    })
    expect(wrapper.text()).toContain('账号或密码错误')
    expect(wrapper.find('button[type="submit"]').attributes('disabled')).toBeDefined()
  })
})
