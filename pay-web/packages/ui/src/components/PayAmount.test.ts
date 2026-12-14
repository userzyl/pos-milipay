import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import PayAmount from './PayAmount.vue'

describe('PayAmount', () => {
  it('优先展示服务端 display，不做换算', () => {
    const wrapper = mount(PayAmount, { props: { display: '¥1,234.56', amountFen: 1 } })
    expect(wrapper.text()).toBe('¥1,234.56')
  })

  it('无 display 时按整数分生成展示串', () => {
    const wrapper = mount(PayAmount, { props: { amountFen: 123456 } })
    expect(wrapper.text()).toBe('1,234.56')
  })

  it('无值时使用占位符', () => {
    const wrapper = mount(PayAmount, { props: { placeholder: '—' } })
    expect(wrapper.text()).toBe('—')
  })
})
