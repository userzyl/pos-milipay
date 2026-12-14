import { afterEach, describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { nextTick } from 'vue'
import PayDrawer from './PayDrawer.vue'

afterEach(() => {
  document.body.style.removeProperty('overflow')
})

describe('PayDrawer', () => {
  it('open 为 false 时不渲染面板', () => {
    const wrapper = mount(PayDrawer, { props: { open: false, title: '号源详情' } })
    expect(wrapper.find('[role="dialog"]').exists()).toBe(false)
  })

  it('打开后渲染标题、锁背景滚动，Esc 触发关闭', async () => {
    const wrapper = mount(PayDrawer, {
      props: { open: true, title: '号源详情', subtitle: 'SRC_001' },
      attachTo: document.body
    })
    expect(wrapper.find('[role="dialog"]').attributes('aria-modal')).toBe('true')
    expect(wrapper.text()).toContain('SRC_001')
    expect(document.body.style.overflow).toBe('hidden')

    document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape' }))
    await nextTick()
    expect(wrapper.emitted('close')).toHaveLength(1)
    wrapper.unmount()
  })

  it('关闭按钮带可读名并回传 close', async () => {
    const wrapper = mount(PayDrawer, { props: { open: true, title: '详情' } })
    const button = wrapper.find('button[aria-label="关闭"]')
    expect(button.exists()).toBe(true)
    await button.trigger('click')
    expect(wrapper.emitted('close')).toHaveLength(1)
    wrapper.unmount()
  })
})
