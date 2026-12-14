import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import WorkbenchView from './WorkbenchView.vue'

describe('WorkbenchView', () => {
  it('渲染标题、说明与指标卡', () => {
    const wrapper = mount(WorkbenchView, {
      props: {
        title: '平台工作台',
        description: '今日概览',
        cards: [{ label: '今日交易额', value: '¥12,345.67', description: '较昨日 +5%' }]
      }
    })
    expect(wrapper.text()).toContain('平台工作台')
    expect(wrapper.text()).toContain('今日交易额')
    expect(wrapper.text()).toContain('¥12,345.67')
  })
})
