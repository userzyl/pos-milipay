import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import PayLineChart from './PayLineChart.vue'

describe('PayLineChart', () => {
  it('渲染折线、面积与无障碍名称', () => {
    const wrapper = mount(PayLineChart, {
      props: {
        label: '近 7 日交易额',
        items: [
          { label: '周一', value: 120, display: '120.00' },
          { label: '周二', value: 300, display: '300.00' },
          { label: '周三', value: 240, display: '240.00' }
        ]
      }
    })
    expect(wrapper.find('svg').exists()).toBe(true)
    expect(wrapper.find('.pay-line__line').attributes('d')).toContain('L')
    expect(wrapper.find('svg').attributes('aria-label')).toContain('近 7 日交易额')
    expect(wrapper.findAll('.pay-line__dot')).toHaveLength(3)
    expect(wrapper.text()).toContain('周一')
  })

  it('空数据时显示空态，不画成一条满线', () => {
    const wrapper = mount(PayLineChart, { props: { items: [], label: '趋势' } })
    expect(wrapper.find('svg').exists()).toBe(false)
    expect(wrapper.text()).toContain('暂无数据')
  })

  it('全为 0 时上限归一为 1，不出现除零', () => {
    const wrapper = mount(PayLineChart, {
      props: { items: [{ label: 'A', value: 0 }, { label: 'B', value: 0 }] }
    })
    const d = wrapper.find('.pay-line__line').attributes('d') ?? ''
    expect(d).not.toContain('NaN')
  })
})
