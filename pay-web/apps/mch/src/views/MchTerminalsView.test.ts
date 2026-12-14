import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import MchTerminalsView from './MchTerminalsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/mch', () => ({
  fetchMchTerminals: vi.fn(),
  saveMchTerminal: vi.fn(),
  unbindMchTerminal: vi.fn()
}))

import { fetchMchTerminals } from '@/api/mch'

const terminal = {
  id: 1,
  terminal_no: 'T_001',
  store_no: 'S_001',
  device_type: 'POS',
  bind_status: 'BOUND',
  status: 'ACTIVE',
  bound_at: null,
  last_online_at: '2026-12-06T00:00:00+08:00'
}

describe('P-MC-08 MchTerminalsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchMchTerminals).mockReset()
  })

  it('渲染终端列表，不显示 SN 密文', async () => {
    vi.mocked(fetchMchTerminals).mockResolvedValue([terminal])
    const wrapper = mount(MchTerminalsView)
    await flushPromises()
    expect(wrapper.text()).toContain('T_001')
    expect(wrapper.text()).toContain('POS')
    expect(wrapper.text()).not.toContain('sn_cipher')
  })

  it('空态、错误态与权限', async () => {
    vi.mocked(fetchMchTerminals).mockResolvedValue([])
    const empty = mount(MchTerminalsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无终端')

    vi.mocked(fetchMchTerminals).mockRejectedValue(new Error('终端失败'))
    const failed = mount(MchTerminalsView)
    await flushPromises()
    expect(failed.text()).toContain('终端失败')

    authMock.can.mockReturnValue(false)
    const forbidden = mount(MchTerminalsView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')
  })
})
