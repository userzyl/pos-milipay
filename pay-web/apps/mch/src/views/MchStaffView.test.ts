import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import MchStaffView from './MchStaffView.vue'

const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/mch', () => ({
  fetchMchStaff: vi.fn(),
  createMchStaff: vi.fn(),
  changeMchStaffRole: vi.fn(),
  changeMchStaffStatus: vi.fn()
}))

import { createMchStaff, fetchMchStaff } from '@/api/mch'

const staff = {
  userNo: 'U_001',
  tenantId: 't_1',
  ownerType: 'MCH',
  loginName: 'cashier',
  status: 'ACTIVE',
  createdAt: '2026-12-01T00:00:00+08:00',
  roles: 'MCH_ADMIN'
}
function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-MC-10 MchStaffView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    authMock.readonly = false
    vi.mocked(fetchMchStaff).mockReset()
    vi.mocked(createMchStaff).mockReset()
  })

  it('渲染员工列表与角色', async () => {
    vi.mocked(fetchMchStaff).mockResolvedValue(page([staff]))
    const wrapper = mount(MchStaffView)
    await flushPromises()
    expect(wrapper.text()).toContain('cashier')
    expect(wrapper.text()).toContain('MCH_ADMIN')
    expect(wrapper.text()).toContain('正常')
  })

  it('空态、错误态与权限', async () => {
    vi.mocked(fetchMchStaff).mockResolvedValue(page([]))
    const empty = mount(MchStaffView)
    await flushPromises()
    expect(empty.text()).toContain('暂无员工')

    vi.mocked(fetchMchStaff).mockRejectedValue(new Error('员工失败'))
    const failed = mount(MchStaffView)
    await flushPromises()
    expect(failed.text()).toContain('员工失败')

    authMock.can.mockReturnValue(false)
    const forbidden = mount(MchStaffView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')
  })

  it('新增员工不发密码明文', async () => {
    vi.mocked(fetchMchStaff).mockResolvedValue(page([]))
    vi.mocked(createMchStaff).mockResolvedValue(staff)
    const wrapper = mount(MchStaffView)
    await flushPromises()
    const open = wrapper.findAll('button').find((button) => button.text() === '新增员工')
    await open?.trigger('click')
    await wrapper.find('.create-form input').setValue('newstaff')
    await wrapper.find('.create-form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(createMchStaff)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(createMchStaff).mock.calls[0]?.[0]).toEqual({
      login_name: 'newstaff',
      role_code: 'MCH_ADMIN'
    })
  })

  it('只读态隐藏新增入口', async () => {
    authMock.readonly = true
    vi.mocked(fetchMchStaff).mockResolvedValue(page([staff]))
    const wrapper = mount(MchStaffView)
    await flushPromises()
    expect(wrapper.findAll('button').map((button) => button.text())).not.toContain('新增员工')
  })
})
