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

  /*
   * 弹窗尺寸切换（标准 / 宽 / 全屏）。
   *
   * 守的是"字段多的表单必须能放大"这条可用性要求：
   * 打开时定死宽度意味着用户要么在一列里挤到底，要么为了一个大表单
   * 把所有弹窗都设成大号 —— 两种都不可接受。
   */
  describe('尺寸切换', () => {
    afterEach(() => {
      window.localStorage.removeItem('pos-web:dialog-size')
      Object.defineProperty(window, 'innerWidth', { configurable: true, writable: true, value: 1440 })
    })

    it('标头有尺寸切换按钮，默认标准档', async () => {
      const wrapper = mount(PayDrawer, { props: { open: true, title: '新建' } })
      const toggle = wrapper.find('.pay-modal__size')
      expect(toggle.exists()).toBe(true)
      expect(toggle.attributes('aria-label')).toContain('切换弹窗尺寸')
      expect(wrapper.find('[data-dialog-size]').attributes('data-dialog-size')).toBe('standard')
      wrapper.unmount()
    })

    it('点击循环 标准 → 宽 → 全屏 → 标准', async () => {
      const wrapper = mount(PayDrawer, { props: { open: true, title: '新建' } })
      const toggle = () => wrapper.find('.pay-modal__size')

      await toggle().trigger('click')
      await nextTick()
      expect(wrapper.find('[data-dialog-size]').attributes('data-dialog-size')).toBe('wide')

      await toggle().trigger('click')
      await nextTick()
      const panel = wrapper.find('[data-dialog-size]')
      expect(panel.attributes('data-dialog-size')).toBe('full')
      expect(panel.classes()).toContain('is-size-full')

      await toggle().trigger('click')
      await nextTick()
      expect(wrapper.find('[data-dialog-size]').attributes('data-dialog-size')).toBe('standard')
      wrapper.unmount()
    })

    it('全屏时 aria-pressed 为 true', async () => {
      const wrapper = mount(PayDrawer, { props: { open: true, title: '新建' } })
      await wrapper.find('.pay-modal__size').trigger('click') // → wide
      await wrapper.find('.pay-modal__size').trigger('click') // → full
      await nextTick()
      expect(wrapper.find('.pay-modal__size').attributes('aria-pressed')).toBe('true')
      wrapper.unmount()
    })

    it('宽档被记住并在下次打开沿用', async () => {
      const first = mount(PayDrawer, { props: { open: true, title: '新建' } })
      await first.find('.pay-modal__size').trigger('click') // → wide
      await nextTick()
      expect(window.localStorage.getItem('pos-web:dialog-size')).toBe('wide')
      first.unmount()

      const second = mount(PayDrawer, { props: { open: true, title: '新建' } })
      await nextTick()
      expect(second.find('[data-dialog-size]').attributes('data-dialog-size')).toBe('wide')
      second.unmount()
    })

    it('关闭时全屏降回标准（避免下次打开意外全屏）', async () => {
      const wrapper = mount(PayDrawer, { props: { open: true, title: '新建' } })
      await wrapper.find('.pay-modal__size').trigger('click') // → wide
      await wrapper.find('.pay-modal__size').trigger('click') // → full
      await nextTick()
      expect(wrapper.find('[data-dialog-size]').attributes('data-dialog-size')).toBe('full')

      await wrapper.setProps({ open: false })
      await nextTick()
      await wrapper.setProps({ open: true })
      await nextTick()
      expect(wrapper.find('[data-dialog-size]').attributes('data-dialog-size')).toBe('standard')
      wrapper.unmount()
    })

    it('小屏（<768）隐藏尺寸按钮', async () => {
      Object.defineProperty(window, 'innerWidth', { configurable: true, writable: true, value: 480 })
      window.dispatchEvent(new Event('resize'))
      const wrapper = mount(PayDrawer, { props: { open: true, title: '新建' } })
      await nextTick()
      expect(wrapper.find('.pay-modal__size').exists()).toBe(false)
      wrapper.unmount()
    })
  })
})
