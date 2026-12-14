import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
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
})
