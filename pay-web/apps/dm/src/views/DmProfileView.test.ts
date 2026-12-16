import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import DmProfileView from './DmProfileView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/dm', () => ({
  fetchDmProfile: vi.fn(),
  updateDmProfile: vi.fn(),
  submitDmProfile: vi.fn()
}))

import { fetchDmProfile, submitDmProfile, updateDmProfile } from '@/api/dm'

const profile = {
  mch_no: 'DM_001',
  tenant_id: 't_1',
  mch_name: '直连商户',
  sp_no: '0',
  entry_mode: 'DIRECT',
  category_code: '5411',
  status: 'ACTIVE',
  risk_level: 'L1',
  apply_no: 'AP_001',
  apply_step: 'ACTIVATED',
  apply_status: 'PASSED'
}

describe('P-DM-05 DmProfileView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchDmProfile).mockReset()
    vi.mocked(updateDmProfile).mockReset()
    vi.mocked(submitDmProfile).mockReset()
  })

  it('渲染直连商户资料', async () => {
    vi.mocked(fetchDmProfile).mockResolvedValue(profile)
    const wrapper = mount(DmProfileView)
    await flushPromises()
    expect(wrapper.text()).toContain('DM_001')
    expect(wrapper.text()).toContain('直连商户')
    expect(wrapper.text()).toContain('已开通')
  })

  it('保存资料与提交变更', async () => {
    vi.mocked(fetchDmProfile).mockResolvedValue(profile)
    vi.mocked(updateDmProfile).mockResolvedValue({ ...profile, mch_name: '新名称' })
    vi.mocked(submitDmProfile).mockResolvedValue({ change_no: 'CH_001', status: 'PENDING' })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(DmProfileView)
    await flushPromises()
    const edit = wrapper.findAll('button').find((button) => button.text() === '编辑资料')
    await edit?.trigger('click')
    await flushPromises()
    await wrapper.find('form input').setValue('新名称')
    await wrapper.find('form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(updateDmProfile)).toHaveBeenCalledTimes(1)

    await edit?.trigger('click')
    await flushPromises()
    const submit = wrapper.findAll('button').find((button) => button.text() === '提交变更')
    await submit?.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('CH_001')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchDmProfile).mockResolvedValue(profile)
    const wrapper = mount(DmProfileView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })
})
