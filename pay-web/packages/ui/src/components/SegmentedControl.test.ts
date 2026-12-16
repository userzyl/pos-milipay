import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import SegmentedControl from '../patterns/SegmentedControl.vue'

/**
 * 分段控件：语义是「同一实体的几种看法」，不是「几个页面」。
 *
 * 这些断言守的是**语义正确性**：它必须用 `radiogroup`/`radio`，
 * 而不是 `tablist`/`tab` —— 因为它的选项不切换页面、不写 URL，
 * 用 tab 会让人（和读屏软件）以为可以深链到"按商户"这个独立视图。
 */
const items = [
  { key: 'source', label: '按号源' },
  { key: 'merchant', label: '按商户' },
  { key: 'pool', label: '机动池与回收', count: 3 }
]

describe('SegmentedControl', () => {
  it('使用 radiogroup / radio 语义（不是 tablist / tab）', () => {
    const wrapper = mount(SegmentedControl, {
      props: { items, modelValue: 'source', label: '分配视角' }
    })
    const root = wrapper.find('.segmented-control')
    expect(root.attributes('role')).toBe('radiogroup')
    expect(root.attributes('aria-label')).toBe('分配视角')

    const options = wrapper.findAll('[role="radio"]')
    expect(options).toHaveLength(3)
    // 不得出现 tab 语义（那是"切换面板"的意思，与分区不同）
    expect(wrapper.find('[role="tablist"]').exists()).toBe(false)
    expect(wrapper.find('[role="tab"]').exists()).toBe(false)
  })

  it('当前选中项 aria-checked=true 且只有它能被 Tab 聚焦', () => {
    const wrapper = mount(SegmentedControl, {
      props: { items, modelValue: 'merchant', label: '分配视角' }
    })
    const options = wrapper.findAll('[role="radio"]')
    expect(options[0]?.attributes('aria-checked')).toBe('false')
    expect(options[1]?.attributes('aria-checked')).toBe('true')
    expect(options[0]?.attributes('tabindex')).toBe('-1')
    expect(options[1]?.attributes('tabindex')).toBe('0')
  })

  it('点击某一项回传 modelValue', async () => {
    const wrapper = mount(SegmentedControl, {
      props: { items, modelValue: 'source', label: '分配视角' }
    })
    await wrapper.findAll('[role="radio"]')[2]?.trigger('click')
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual(['pool'])
  })

  it('点击当前项不重复回传（避免无意义的重渲染）', async () => {
    const wrapper = mount(SegmentedControl, {
      props: { items, modelValue: 'source', label: '分配视角' }
    })
    await wrapper.findAll('[role="radio"]')[0]?.trigger('click')
    expect(wrapper.emitted('update:modelValue')).toBeUndefined()
  })

  it('选项计数在可选时渲染', () => {
    const wrapper = mount(SegmentedControl, {
      props: { items, modelValue: 'source', label: '分配视角' }
    })
    const counts = wrapper.findAll('.segmented-control__count')
    expect(counts).toHaveLength(1)
    expect(counts[0]?.text()).toBe('3')
  })

  it('左右方向键按 WAI-ARIA radiogroup 约定切换选择', async () => {
    const wrapper = mount(SegmentedControl, {
      props: { items, modelValue: 'source', label: '分配视角' }
    })
    await wrapper.find('.segmented-control').trigger('keydown', { key: 'ArrowRight' })
    expect(wrapper.emitted('update:modelValue')?.[0]).toEqual(['merchant'])

    await wrapper.find('.segmented-control').trigger('keydown', { key: 'End' })
    expect(wrapper.emitted('update:modelValue')?.[1]).toEqual(['pool'])
  })
})
