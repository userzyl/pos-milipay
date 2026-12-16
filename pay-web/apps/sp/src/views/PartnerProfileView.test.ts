import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import PartnerProfileView from './PartnerProfileView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/partner', () => ({
  fetchPartnerProfile: vi.fn(),
  updatePartnerProfile: vi.fn(),
  submitPartnerProfile: vi.fn()
}))

import { fetchPartnerProfile, submitPartnerProfile, updatePartnerProfile } from '@/api/partner'

const profile = {
  sp_no: 'SP_001',
  tenant_id: 't_1',
  sp_name: '测试服务商',
  status: 'ENABLED',
  agent_level: 1,
  parent_sp_no: null,
  guarantee_amount: 0,
  contact_mobile_mask: '138****8000'
}

describe('P-SP-10 PartnerProfileView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchPartnerProfile).mockReset()
    vi.mocked(updatePartnerProfile).mockReset()
    vi.mocked(submitPartnerProfile).mockReset()
  })

  it('渲染服务商档案', async () => {
    vi.mocked(fetchPartnerProfile).mockResolvedValue(profile)
    const wrapper = mount(PartnerProfileView)
    await flushPromises()
    expect(wrapper.text()).toContain('SP_001')
    expect(wrapper.text()).toContain('测试服务商')
    expect(wrapper.text()).toContain('启用')
  })

  it('保存资料调用更新接口', async () => {
    vi.mocked(fetchPartnerProfile).mockResolvedValue(profile)
    vi.mocked(updatePartnerProfile).mockResolvedValue({ ...profile, sp_name: '新名称' })
    const wrapper = mount(PartnerProfileView)
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '编辑资料')?.trigger('click')
    await flushPromises()
    await wrapper.find('form input').setValue('新名称')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(updatePartnerProfile)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(updatePartnerProfile).mock.calls[0]?.[0]).toMatchObject({
      sp_name: '新名称'
    })
  })

  it('提交审核显示回执', async () => {
    vi.mocked(fetchPartnerProfile).mockResolvedValue(profile)
    vi.mocked(submitPartnerProfile).mockResolvedValue({
      sp_no: 'SP_001',
      tenant_id: 't_1',
      submit_status: 'PENDING',
      submitted_at: '2026-12-06T10:00:00+08:00'
    })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(PartnerProfileView)
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '编辑资料')?.trigger('click')
    await flushPromises()
    const submit = wrapper.findAll('button').find((button) => button.text() === '提交审核')
    await submit?.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('PENDING')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchPartnerProfile).mockResolvedValue(profile)
    const wrapper = mount(PartnerProfileView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })
})
