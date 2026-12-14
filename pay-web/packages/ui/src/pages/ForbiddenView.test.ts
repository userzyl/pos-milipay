import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import ForbiddenView from './ForbiddenView.vue'
import NotFoundView from './NotFoundView.vue'

describe('错误页', () => {
  it('403 页显示权限说明与 request_id', () => {
    const wrapper = mount(ForbiddenView, { props: { requestId: 'req_403' } })
    expect(wrapper.text()).toContain('无访问权限')
    expect(wrapper.text()).toContain('req_403')
  })

  it('404 页与权限不足同形，不暴露资源存在性', () => {
    const wrapper = mount(NotFoundView, { props: { requestId: 'req_404' } })
    expect(wrapper.text()).toContain('页面不存在')
    expect(wrapper.text()).toContain('req_404')
  })
})
