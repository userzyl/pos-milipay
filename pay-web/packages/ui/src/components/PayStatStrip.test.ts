import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import PayStatStrip from './PayStatStrip.vue'

const items = [
  { label: '待处理差异', value: '12', unit: '笔', hint: '含超 24 小时 2 笔' },
  { label: '在途金额', value: '8,400.00', unit: '元', delta: '+120.00', tone: 'up' as const }
]

describe('PayStatStrip', () => {
  it('首项为主数，其余为辅助数', () => {
    const wrapper = mount(PayStatStrip, { props: { items } })
    const cells = wrapper.findAll('.pay-stat-strip__item')
    expect(cells).toHaveLength(2)
    expect(cells[0]?.classes()).toContain('is-lead')
    expect(cells[1]?.classes()).not.toContain('is-lead')
  })

  it('渲染单位、增量与语义色，不做数值换算', () => {
    const wrapper = mount(PayStatStrip, { props: { items } })
    const text = wrapper.text()
    expect(text).toContain('待处理差异')
    expect(text).toContain('12')
    expect(text).toContain('8,400.00')
    expect(text).toContain('+120.00')
    expect(wrapper.find('.pay-stat-strip__value.is-up').exists()).toBe(true)
  })

  it('无障碍名可覆盖', () => {
    const wrapper = mount(PayStatStrip, { props: { items, label: '风控概览' } })
    expect(wrapper.find('dl').attributes('aria-label')).toBe('风控概览')
  })
})
