import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import MchProfileView from './MchProfileView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/mch', () => ({
  fetchMchProfile: vi.fn(),
  fetchMchGeneralProfile: vi.fn(),
  updateMchProfile: vi.fn(),
  saveMchChange: vi.fn()
}))

import { fetchMchGeneralProfile, fetchMchProfile, saveMchChange, updateMchProfile } from '@/api/mch'

const profile = {
  mch_no: 'MCH_001',
  tenant_id: 't_1',
  mch_name: '测试商户',
  sp_no: 'SP_001',
  entry_mode: 'INDIRECT',
  category_code: '5411',
  status: 'ACTIVE',
  risk_level: 'L1',
  apply_no: 'AP_001',
  apply_step: 'ACTIVATED',
  apply_status: 'PASSED'
}

describe('P-MC-12 MchProfileView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchMchProfile).mockReset()
    vi.mocked(fetchMchGeneralProfile).mockReset()
    vi.mocked(fetchMchGeneralProfile).mockResolvedValue({
      mch_no: 'MCH_001',
      tenant_id: 't_1',
      contact_name: '',
      contact_phone: '',
      address: '',
      business_hours: '',
      remark: ''
    })
    vi.mocked(updateMchProfile).mockReset()
    vi.mocked(saveMchChange).mockReset()
  })

  it('渲染商户资料与只读进件状态', async () => {
    vi.mocked(fetchMchProfile).mockResolvedValue(profile)
    const wrapper = mount(MchProfileView)
    await flushPromises()
    expect(wrapper.text()).toContain('MCH_001')
    expect(wrapper.text()).toContain('测试商户')
    expect(wrapper.text()).toContain('ACTIVATED')
  })

  it('保存白名单字段与提交变更', async () => {
    vi.mocked(fetchMchProfile).mockResolvedValue(profile)
    vi.mocked(updateMchProfile).mockResolvedValue({ ...profile, mch_name: '新名称' })
    vi.mocked(saveMchChange).mockResolvedValue({})
    const wrapper = mount(MchProfileView)
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '编辑基础资料')?.trigger('click')
    await flushPromises()
    await wrapper.find('form input').setValue('新名称')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(updateMchProfile)).toHaveBeenCalledTimes(1)

    await wrapper.findAll('button').find((button) => button.text() === '提交变更单')?.trigger('click')
    await flushPromises()
    const changeForm = wrapper.findAll('form').at(-1)
    await changeForm?.find('input').setValue('DOC_1')
    await changeForm?.trigger('submit')
    await flushPromises()
    expect(vi.mocked(saveMchChange)).toHaveBeenCalledTimes(1)
    expect(wrapper.text()).toContain('变更单已提交')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchMchProfile).mockResolvedValue(profile)
    const wrapper = mount(MchProfileView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })
})
