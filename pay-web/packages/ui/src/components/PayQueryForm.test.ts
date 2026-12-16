import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import { h, nextTick } from 'vue'
import PayQueryForm from './PayQueryForm.vue'

describe('PayQueryForm', () => {
  it('提交触发查询事件，重置触发重置事件', async () => {
    const wrapper = mount(PayQueryForm, {
      slots: { default: '<label>关键字<input name="keyword" /></label>' }
    })

    await wrapper.find('form').trigger('submit')
    expect(wrapper.emitted('search')).toHaveLength(1)

    const buttons = wrapper.findAll('button')
    await buttons.at(1)?.trigger('click')
    expect(wrapper.emitted('reset')).toHaveLength(1)
  })

  it('支持自定义按钮文案与加载态', () => {
    const wrapper = mount(PayQueryForm, {
      props: { loading: true, submitText: '筛选', resetText: '清空' }
    })
    expect(wrapper.text().replace(/\s/g, '')).toContain('筛选')
    expect(wrapper.text().replace(/\s/g, '')).toContain('清空')
    expect(wrapper.find('button[type="submit"]').attributes('disabled')).toBeDefined()
  })

  /*
   * 「更多筛选」折叠（日志页 10 个字段的场景）。
   * 守的是"用户来这页是看结果的，不是看筛选框的"——
   * 窄屏上 10 个字段会排成 4–5 行，把表格挤出首屏。
   */
  describe('更多筛选折叠', () => {
    const manyFields = () =>
      Array.from({ length: 10 }, (_, i) => h('label', { class: 'field' }, `字段${i + 1}`))

    it('未开启 collapsible 时不显示「更多筛选」按钮', () => {
      const wrapper = mount(PayQueryForm, { slots: { default: manyFields } })
      expect(wrapper.find('.pay-query-form__more').exists()).toBe(false)
      // 字段全部渲染
      expect(wrapper.findAll('.field')).toHaveLength(10)
    })

    it('开启后显示「更多筛选」按钮，点击切换展开态', async () => {
      const wrapper = mount(PayQueryForm, {
        props: { collapsible: true, primaryCount: 4 },
        slots: { default: manyFields }
      })
      const more = wrapper.find('.pay-query-form__more')
      expect(more.exists()).toBe(true)
      expect(more.attributes('aria-expanded')).toBe('false')
      expect(more.text()).toBe('更多筛选')

      await more.trigger('click')
      expect(wrapper.find('.pay-query-form__more').attributes('aria-expanded')).toBe('true')
      expect(wrapper.find('.pay-query-form__more').text()).toBe('收起筛选')
    })

    it('primaryCount 决定前几个可见：第 N 个之后打 is-overflow', async () => {
      /*
       * 断言的是**实际生效的标记**，而不是 CSS 变量 ——
       * 因为 `nth-child(n + var(--x))` 是无效选择器（会被浏览器整条丢弃），
       * 只断言变量存在会给出"看起来在、其实没生效"的假绿。
       */
      const wrapper = mount(PayQueryForm, {
        props: { collapsible: true, primaryCount: 4 },
        slots: { default: manyFields }
      })
      await nextTick()
      const fields = wrapper.findAll('.field')
      expect(fields).toHaveLength(10)
      // 前 4 个不隐藏
      for (let i = 0; i < 4; i += 1) {
        expect(fields[i]?.classes(), `第 ${i + 1} 个字段不应被折叠`).not.toContain('is-overflow')
      }
      // 第 5 个起隐藏
      for (let i = 4; i < 10; i += 1) {
        expect(fields[i]?.classes(), `第 ${i + 1} 个字段应被折叠`).toContain('is-overflow')
      }
    })
  })
})
