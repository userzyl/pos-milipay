import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import PayDetailPanel from './PayDetailPanel.vue'

describe('PayDetailPanel', () => {
  it('渲染 key-value 并触发关闭', async () => {
    const wrapper = mount(PayDetailPanel, {
      props: {
        title: '交易详情',
        items: [{ label: '支付单号', value: 'PAY_001' }]
      }
    })
    expect(wrapper.text()).toContain('交易详情')
    expect(wrapper.text()).toContain('PAY_001')
    await wrapper.find('button').trigger('click')
    expect(wrapper.emitted('close')).toHaveLength(1)
  })
})
