import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import type { VisibleMenuSection } from '@pos-web/access'
import ConsoleLayout from './ConsoleLayout.vue'

const menus: VisibleMenuSection[] = [
  {
    key: 'trade',
    label: '交易',
    items: [
      { key: 'orders', label: '交易查询', path: '/admin/trade/orders', disabled: false },
      {
        key: 'help',
        label: '帮助',
        path: '/admin/help',
        disabled: true,
        statusText: '即将开放'
      }
    ]
  }
]

describe('ConsoleLayout', () => {
  it('渲染菜单、用户与只读提示', () => {
    const wrapper = mount(ConsoleLayout, {
      props: {
        title: '平台运营',
        menus,
        activePath: '/admin/trade/orders',
        userName: '张三',
        readonly: true
      }
    })
    expect(wrapper.text()).toContain('平台运营')
    expect(wrapper.text()).toContain('交易查询')
    expect(wrapper.text()).toContain('即将开放')
    expect(wrapper.text()).toContain('只读浏览')
    expect(wrapper.find('.pay-console__link.is-active').text()).toBe('交易查询')
  })

  it('可点击菜单触发导航，退出触发登出', async () => {
    const wrapper = mount(ConsoleLayout, { props: { title: '平台运营', menus } })
    await wrapper.find('a.pay-console__link').trigger('click')
    expect(wrapper.emitted('navigate')?.[0]).toEqual(['/admin/trade/orders'])

    // 退出按钮用 data-action 定位，不依赖按钮在顶栏中的排序
    // （顶栏还可能有主题切换等按钮，按索引取会随新功能漂移）
    const logout = wrapper.find('[data-action="logout"]')
    await logout.trigger('click')
    expect(wrapper.emitted('logout')).toHaveLength(1)
  })

  it('主题切换按钮在顶栏，点击后写 html[data-theme] 且可重复轮转', async () => {
    localStorage.clear()
    const wrapper = mount(ConsoleLayout, { props: { title: '平台运营', menus } })
    const toggle = wrapper.find('.pay-console__theme')
    expect(toggle.exists()).toBe(true)
    expect(toggle.attributes('aria-label')).toContain('外观')

    await toggle.trigger('click')
    const first = document.documentElement.dataset.theme
    expect(['light', 'dark']).toContain(first)

    await toggle.trigger('click')
    expect(document.documentElement.dataset.theme).not.toBe(first)
    localStorage.clear()
    delete document.documentElement.dataset.theme
  })

  it('hideThemeToggle 时顶栏不出现主题按钮', () => {
    const wrapper = mount(ConsoleLayout, {
      props: { title: '收银台', menus, hideThemeToggle: true }
    })
    expect(wrapper.find('.pay-console__theme').exists()).toBe(false)
  })
})
