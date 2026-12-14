import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import PayEmptyArt from './PayEmptyArt.vue'

describe('PayEmptyArt', () => {
  it('纯装饰：对读屏隐藏，且不含文字', () => {
    const wrapper = mount(PayEmptyArt)
    const svg = wrapper.find('svg')
    expect(svg.attributes('aria-hidden')).toBe('true')
    expect(svg.attributes('role')).toBe('presentation')
    expect(wrapper.text()).toBe('')
  })

  it('按 variant 换标记', () => {
    const search = mount(PayEmptyArt, { props: { variant: 'search' } })
    expect(search.find('svg').classes()).toContain('is-search')
    expect(search.findAll('circle').length).toBeGreaterThan(0)

    const error = mount(PayEmptyArt, { props: { variant: 'error' } })
    expect(error.find('svg').classes()).toContain('is-error')
  })
})
