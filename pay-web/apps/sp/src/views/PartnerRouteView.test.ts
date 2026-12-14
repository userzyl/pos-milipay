import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import PartnerRouteView from './PartnerRouteView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/partner', () => ({ partnerRouteView: vi.fn() }))

import { partnerRouteView } from '@/api/partner'

const decision = {
  ok: true,
  selected_source_no: 'SRC_SP_001',
  selected_channel_code: 'wxpay',
  no_route_reason: null,
  candidates: [{ source_no: 'SRC_SP_001', channel_code: 'wxpay' }],
  eliminated: [{ source_no: 'SRC_OTHER', step: 'COST', reason: 'hidden' }],
  elapsed_ms: 12
}

describe('P-SP-04 PartnerRouteView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(partnerRouteView).mockReset()
  })

  it('查询只展示命中号源与候选，不展示淘汰细节', async () => {
    vi.mocked(partnerRouteView).mockResolvedValue(decision)
    const wrapper = mount(PartnerRouteView)
    const inputs = wrapper.findAll('input')
    await inputs.at(0)?.setValue('MCH_001')
    await inputs.at(1)?.setValue('wxpay')
    await inputs.at(2)?.setValue('NATIVE')
    await inputs.at(3)?.setValue('5411')
    await inputs.at(4)?.setValue('1000')
    await wrapper.find('form').trigger('submit')
    await flushPromises()

    expect(wrapper.text()).toContain('SRC_SP_001')
    expect(wrapper.text()).toContain('12 ms')
    expect(wrapper.text()).not.toContain('COST')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    const wrapper = mount(PartnerRouteView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })
})
