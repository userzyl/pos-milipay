import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import PayTabs from './PayTabs.vue'

const items = [
  { key: 'rule', label: '规则' },
  { key: 'list', label: '名单', count: 3 }
] as const

describe('PayTabs', () => {
  it('渲染页签与计数，点击切换回传 key', async () => {
    const wrapper = mount(PayTabs, { props: { items, modelValue: 'rule' } })
    const tabs = wrapper.findAll('[role="tab"]')
    expect(tabs).toHaveLength(2)
    expect(wrapper.text()).toContain('名单')
    expect(wrapper.text()).toContain('3')
    expect(tabs[0]?.attributes('aria-selected')).toBe('true')
    await tabs[1]?.trigger('click')
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual(['list'])
  })

  it('方向键在页签间移动并聚焦目标', async () => {
    const wrapper = mount(PayTabs, {
      props: { items, modelValue: 'rule' },
      attachTo: document.body
    })
    await wrapper.find('[role="tablist"]').trigger('keydown', { key: 'ArrowRight' })
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual(['list'])
    expect(document.activeElement?.getAttribute('data-tab')).toBe('list')
    wrapper.unmount()
  })

  it('当前页签可被 Tab 聚焦，其余为 -1', () => {
    const wrapper = mount(PayTabs, { props: { items, modelValue: 'list' } })
    const tabs = wrapper.findAll('[role="tab"]')
    expect(tabs[0]?.attributes('tabindex')).toBe('-1')
    expect(tabs[1]?.attributes('tabindex')).toBe('0')
  })
})
