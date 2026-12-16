import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import PayDetailPanel from './PayDetailPanel.vue'

/**
 * 详情面板现在是**模态弹层**（`role="dialog"`），不再是内嵌卡片。
 * 这里顺带守住"它必须有 dialog 语义"—— 用户截图 #3 的诉求就是"点了详情要弹出来"。
 */
describe('PayDetailPanel', () => {
  it('渲染 key-value 并触发关闭', async () => {
    const wrapper = mount(PayDetailPanel, {
      props: {
        title: '交易详情',
        items: [{ label: '支付单号', value: 'PAY_001' }]
      }
    })
    expect(wrapper.find('[role="dialog"]').exists()).toBe(true)
    expect(wrapper.text()).toContain('交易详情')
    expect(wrapper.text()).toContain('PAY_001')
    /*
     * 关闭按钮按 class 找，而不是 `find('button')`。
     * 改成语义弹层后，header 里的第一个按钮是「切换弹窗尺寸」——
     * 用 `find('button')` 断言关闭会误点到尺寸按钮（这个断言当初也是蒙对的）。
     */
    await wrapper.find('.pay-modal__close').trigger('click')
    expect(wrapper.emitted('close')).toHaveLength(1)
  })
})
