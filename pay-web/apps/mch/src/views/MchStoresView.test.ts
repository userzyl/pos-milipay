import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import MchStoresView from './MchStoresView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/mch', () => ({
  fetchMchStores: vi.fn(),
  saveMchStore: vi.fn(),
  changeMchStoreStatus: vi.fn()
}))

import { fetchMchStores } from '@/api/mch'

const store = {
  id: 1,
  store_no: 'S_001',
  store_name: '门店一',
  address: '地址',
  business_hours: '09-21',
  app_id: 'APP_1',
  status: 'ACTIVE'
}

describe('P-MC-07 MchStoresView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchMchStores).mockReset()
  })

  it('渲染门店列表', async () => {
    vi.mocked(fetchMchStores).mockResolvedValue([store])
    const wrapper = mount(MchStoresView)
    await flushPromises()
    expect(wrapper.text()).toContain('S_001')
    expect(wrapper.text()).toContain('门店一')
    expect(wrapper.text()).toContain('正常')
  })

  it('空态、错误态与权限', async () => {
    vi.mocked(fetchMchStores).mockResolvedValue([])
    const empty = mount(MchStoresView)
    await flushPromises()
    expect(empty.text()).toContain('暂无门店')

    vi.mocked(fetchMchStores).mockRejectedValue(new Error('门店失败'))
    const failed = mount(MchStoresView)
    await flushPromises()
    expect(failed.text()).toContain('门店失败')

    authMock.can.mockReturnValue(false)
    const forbidden = mount(MchStoresView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')
  })
})
