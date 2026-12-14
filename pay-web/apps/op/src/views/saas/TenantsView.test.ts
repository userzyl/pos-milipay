import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import TenantsView from './TenantsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/saas', () => ({
  fetchTenants: vi.fn(),
  fetchTenantDetail: vi.fn(),
  closeTenant: vi.fn()
}))

import { closeTenant, fetchTenants } from '@/api/saas'

const tenant = {
  lifecycle_no: 'LC_001',
  tenant_id: 't_1',
  tenant_type: 'SP',
  status: 'ACTIVE',
  trial_start_at: null,
  trial_end_at: null,
  activated_at: '2026-12-01T00:00:00+08:00',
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

function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-OP-14 TenantsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchTenants).mockReset()
    vi.mocked(closeTenant).mockReset()
  })

  it('渲染租户列表与状态', async () => {
    vi.mocked(fetchTenants).mockResolvedValue(page([tenant]))
    const wrapper = mount(TenantsView)
    await flushPromises()
    expect(wrapper.text()).toContain('t_1')
    expect(wrapper.text()).toContain('正式')
    expect(wrapper.text()).toContain('PLAN_BASIC')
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
})
