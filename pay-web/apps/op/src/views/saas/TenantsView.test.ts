import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import TenantsView from './TenantsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/saas', () => ({
  fetchTenants: vi.fn(),
  fetchTenantDetail: vi.fn(),
  fetchPlans: vi.fn(),
  createTenant: vi.fn(),
  updateTenant: vi.fn(),
  deleteTenant: vi.fn(),
  closeTenant: vi.fn()
}))

import {
  closeTenant,
  createTenant,
  deleteTenant,
  fetchPlans,
  fetchTenants,
  updateTenant
} from '@/api/saas'

const tenant = {
  lifecycle_no: 'LC_001',
  tenant_id: 't_1',
  tenant_name: '测试租户',
  tenant_type: 'SERVICE_PROVIDER',
  contact_name: '张三',
  contact_mobile: '13800138000',
  account_count: 10,
  status: 'ACTIVE',
  trial_start_at: null,
  trial_end_at: null,
  expire_at: '2027-06-30T00:00:00',
  activated_at: '2026-12-01T00:00:00',
  arrears_since: null,
  frozen_at: null,
  closed_at: null,
  purge_due_at: null,
  close_reason: null,
  onboard_channel: 'SELF',
  owner_staff: null,
  plan_no: 'PLAN_BASIC',
  remark: null
}

const plan = {
  id: 1,
  plan_no: 'PLAN_BASIC',
  plan_name: '基础版',
  tier: 'BASIC',
  quota_txn: 1000,
  quota_mch: 10,
  quota_source: 1,
  feature_json: null,
  menu_codes: null,
  sla_level: 'S1',
  support_level: '标准',
  price: 0,
  status: 'ACTIVE'
}

function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-OP-14 TenantsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchTenants).mockReset()
    vi.mocked(fetchPlans).mockReset()
    vi.mocked(createTenant).mockReset()
    vi.mocked(updateTenant).mockReset()
    vi.mocked(deleteTenant).mockReset()
    vi.mocked(closeTenant).mockReset()
    vi.mocked(fetchPlans).mockResolvedValue([plan])
  })

  it('渲染租户列表、套餐映射与状态', async () => {
    vi.mocked(fetchTenants).mockResolvedValue(page([tenant]))
    const wrapper = mount(TenantsView)
    await flushPromises()
    expect(wrapper.text()).toContain('t_1')
    expect(wrapper.text()).toContain('测试租户')
    expect(wrapper.text()).toContain('基础版')
    expect(wrapper.text()).toContain('正式')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchTenants).mockResolvedValue(page([]))
    const empty = mount(TenantsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无租户')

    vi.mocked(fetchTenants).mockRejectedValue(new Error('租户查询失败'))
    const failed = mount(TenantsView)
    await flushPromises()
    expect(failed.text()).toContain('租户查询失败')
  })

  it('无页面权限显示无访问权限；无注销权限隐藏注销', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchTenants).mockResolvedValue(page([tenant]))
    const forbidden = mount(TenantsView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation((code: string) => code !== 'saas.tenant.close')
    const limited = mount(TenantsView)
    await flushPromises()
    expect(limited.findAll('button').map((button) => button.text())).not.toContain('注销')
  })

  it('注销动作调用写接口并带幂等键', async () => {
    vi.mocked(fetchTenants).mockResolvedValue(page([tenant]))
    vi.mocked(closeTenant).mockResolvedValue({ ...tenant, status: 'CLOSED' })
    vi.spyOn(window, 'prompt').mockReturnValue('APR_001')
    const wrapper = mount(TenantsView)
    await flushPromises()
    const close = wrapper.findAll('button').find((button) => button.text() === '注销')
    await close?.trigger('click')
    await flushPromises()
    expect(vi.mocked(closeTenant)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(closeTenant).mock.calls[0]?.[0]).toMatchObject({
      tenant_id: 't_1',
      approval_no: 'APR_001'
    })
  })

  it('新增租户：打开弹窗、校验必填并提交创建', async () => {
    vi.mocked(fetchTenants).mockResolvedValue(page([tenant]))
    vi.mocked(createTenant).mockResolvedValue({ ...tenant, tenant_id: 'T_NEW', tenant_name: '新租户' })
    const wrapper = mount(TenantsView)
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '新增租户')!.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('新增租户')
    const inputs = wrapper.findAll('.tenant-form input')
    await inputs[0]!.setValue('T_NEW')
    await inputs[1]!.setValue('新租户')
    await wrapper.find('.tenant-form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(createTenant)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(createTenant).mock.calls[0]?.[0]).toMatchObject({
      tenant_id: 'T_NEW',
      tenant_name: '新租户'
    })
  })

  it('修改租户：弹窗表单回填并提交更新', async () => {
    vi.mocked(fetchTenants).mockResolvedValue(page([tenant]))
    vi.mocked(updateTenant).mockResolvedValue({ ...tenant, tenant_name: '测试租户（改）' })
    const wrapper = mount(TenantsView)
    await flushPromises()
    await wrapper.findAll('button').find((button) => button.text() === '修改')!.trigger('click')
    await flushPromises()
    const inputs = wrapper.findAll('.tenant-form input')
    expect((inputs[1]!.element as HTMLInputElement).value).toBe('测试租户')
    await inputs[1]!.setValue('测试租户（改）')
    await wrapper.find('.tenant-form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(updateTenant)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(updateTenant).mock.calls[0]?.[0]).toMatchObject({
      tenant_id: 't_1',
      tenant_name: '测试租户（改）'
    })
  })

  it('删除租户：取消不删除，确认后调用删除接口', async () => {
    vi.mocked(fetchTenants).mockResolvedValue(page([tenant]))
    vi.mocked(deleteTenant).mockResolvedValue(true)
    const wrapper = mount(TenantsView)
    await flushPromises()
    const del = wrapper.findAll('button').find((button) => button.text() === '删除')!
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(false)
    await del.trigger('click')
    await flushPromises()
    expect(vi.mocked(deleteTenant)).not.toHaveBeenCalled()

    confirmSpy.mockReturnValue(true)
    await del.trigger('click')
    await flushPromises()
    expect(vi.mocked(deleteTenant)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(deleteTenant).mock.calls[0]?.[0]).toBe('t_1')
    confirmSpy.mockRestore()
  })
})
