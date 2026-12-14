import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import PayStatusTag from './PayStatusTag.vue'

describe('PayStatusTag', () => {
  it('已知状态显示中文与色调', () => {
    const wrapper = mount(PayStatusTag, { props: { kind: 'payment', code: 'SUCCESS' } })
    expect(wrapper.text()).toBe('支付成功')
    expect(wrapper.find('[data-tone="success"]').exists()).toBe(true)
  })

  it('未知状态原样显示码值，不显示失败', () => {
    const wrapper = mount(PayStatusTag, { props: { kind: 'payment', code: 'CHANNEL_UNKNOWN' } })
    expect(wrapper.text()).toBe('CHANNEL_UNKNOWN')
    expect(wrapper.find('[data-tone="default"]').exists()).toBe(true)
  })
})
