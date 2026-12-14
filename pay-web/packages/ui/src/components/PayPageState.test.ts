import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import PayPageState from './PayPageState.vue'

describe('PayPageState', () => {
  it('加载态显示统一文案', () => {
    const wrapper = mount(PayPageState, { props: { state: 'loading' } })
    expect(wrapper.text()).toContain('加载中')
  })

  it('空态显示说明', () => {
    const wrapper = mount(PayPageState, { props: { state: 'empty', description: '今日暂无交易' } })
    expect(wrapper.text()).toContain('今日暂无交易')
  })

  it('错误态提供重试事件', async () => {
    const wrapper = mount(PayPageState, { props: { state: 'error' } })
    expect(wrapper.text()).toContain('加载失败，请重试')
    await wrapper.find('button').trigger('click')
    expect(wrapper.emitted('retry')).toHaveLength(1)
  })

  it('无权限与只读态可区分', () => {
    expect(mount(PayPageState, { props: { state: 'forbidden' } }).text()).toContain('无访问权限')
    expect(mount(PayPageState, { props: { state: 'readonly' } }).text()).toContain('只读浏览')
  })

  it('空态未传文案时按默认场景（noData）说明原因，不退化成"暂无数据"', () => {
    const wrapper = mount(PayPageState, { props: { state: 'empty' } })
    expect(wrapper.text()).not.toContain('暂无数据')
    expect(wrapper.text()).toContain('当前条件下没有记录')
    expect(wrapper.text()).toContain('调整筛选条件')
  })

  it('emptyScene 可切换空态成因（标题与说明一起变）', () => {
    const notOpened = mount(PayPageState, { props: { state: 'empty', emptyScene: 'notOpened' } })
    expect(notOpened.text()).toContain('该项功能尚未开通')
    expect(notOpened.text()).toContain('不会回收')

    const noPermission = mount(PayPageState, {
      props: { state: 'empty', emptyScene: 'noPermission' }
    })
    expect(noPermission.text()).toContain('没有查看该数据的权限')
    expect(noPermission.text()).toContain('这不是数据为空')
  })

  it('页面传的 title/description 优先于场景文案', () => {
    const wrapper = mount(PayPageState, {
      props: {
        state: 'empty',
        emptyScene: 'notOpened',
        title: '今日无交易',
        description: '门店今天还没开单'
      }
    })
    expect(wrapper.text()).toContain('今日无交易')
    expect(wrapper.text()).toContain('门店今天还没开单')
    expect(wrapper.text()).not.toContain('该项功能尚未开通')
  })
})
