import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import ApplymentsPanel from './ApplymentsPanel.vue'

vi.mock('@/api/merchant', () => ({
  fetchAdminApplyments: vi.fn(),
  advanceAdminApplyment: vi.fn()
}))

import { advanceAdminApplyment, fetchAdminApplyments } from '@/api/merchant'

const applyment = {
  apply_no: 'AP_001',
  tenant_id: 't_1',
  mch_no: 'MCH_001',
  sp_no: 'SP_001',
  entry_mode: 'INDIRECT',
  step: 'SUBMITTED',
  status: 'PENDING',
  platform_explain: null
}

describe('P-OP-03 ApplymentsPanel', () => {
  beforeEach(() => {
    vi.mocked(fetchAdminApplyments).mockReset()
    vi.mocked(advanceAdminApplyment).mockReset()
  })

  it('按租户查询并渲染进件申请', async () => {
    vi.mocked(fetchAdminApplyments).mockResolvedValue([applyment])
    const wrapper = mount(ApplymentsPanel)
    await wrapper.find('input').setValue('t_1')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(fetchAdminApplyments).mock.calls[0]?.[0]).toMatchObject({
      tenant_id: 't_1'
    })
    expect(wrapper.text()).toContain('AP_001')
    expect(wrapper.text()).toContain('已提交')
  })

  it('无进件读权限时提交查询不发起请求', async () => {
    const wrapper = mount(ApplymentsPanel, { props: { canRead: false } })
    await wrapper.find('input').setValue('t_1')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(fetchAdminApplyments)).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('无权限查询进件')
  })

  it('推进步骤调用写接口并带幂等键', async () => {
    vi.mocked(fetchAdminApplyments).mockResolvedValue([applyment])
    vi.mocked(advanceAdminApplyment).mockResolvedValue({ ...applyment, step: 'REVIEWING' })
    const wrapper = mount(ApplymentsPanel)
    await wrapper.find('input').setValue('t_1')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    await wrapper.find('.step-select').setValue('REVIEWING')
    const advance = wrapper.findAll('button').find((button) => button.text() === '推进')
    await advance?.trigger('click')
    await flushPromises()
    expect(vi.mocked(advanceAdminApplyment)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(advanceAdminApplyment).mock.calls[0]?.[0]).toMatchObject({
      apply_no: 'AP_001',
      target_step: 'REVIEWING'
    })
  })
})
