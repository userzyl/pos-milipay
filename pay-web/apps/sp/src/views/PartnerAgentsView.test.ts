import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import PartnerAgentsView from './PartnerAgentsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/partner', () => ({
  fetchPartnerAgents: vi.fn(),
  createPartnerAgent: vi.fn(),
  changePartnerAgentStatus: vi.fn(),
  fetchPartnerPromoters: vi.fn(),
  createPartnerPromoter: vi.fn(),
  changePartnerPromoterStatus: vi.fn(),
  fetchPartnerPromoterRelations: vi.fn()
}))

import { fetchPartnerAgents, fetchPartnerPromoters } from '@/api/partner'

const agent = {
  relation_no: 'REL_001',
  sp_no: 'SP_001',
  parent_no: 'SP_001',
  child_no: 'SP_002',
  level: 2,
  status: 'ACTIVE',
  invite_code: 'INV_001',
  bound_mch_count: 3
}
const promoter = {
  promoter_no: 'PRO_001',
  sp_no: 'SP_001',
  name: '推广员甲',
  invite_code: 'INV_P_001',
  status: 'ACTIVE',
  joined_at: '2026-12-01T00:00:00+08:00',
  bound_mch_count: 2
}
function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-SP-05 PartnerAgentsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchPartnerAgents).mockReset()
    vi.mocked(fetchPartnerPromoters).mockReset()
  })

  it('渲染代理与推广员列表', async () => {
    vi.mocked(fetchPartnerAgents).mockResolvedValue(page([agent]))
    vi.mocked(fetchPartnerPromoters).mockResolvedValue(page([promoter]))
    const wrapper = mount(PartnerAgentsView)
    await flushPromises()
    expect(wrapper.text()).toContain('REL_001')
    expect(wrapper.text()).toContain('PRO_001')
    expect(wrapper.text()).toContain('推广员甲')
  })

  it('无权限时不渲染代理/推广员面板', async () => {
    authMock.can.mockReturnValue(false)
    const wrapper = mount(PartnerAgentsView)
    await flushPromises()
    expect(wrapper.findAll('table')).toHaveLength(0)
  })

  it('无归属关系权限时隐藏归属关系入口', async () => {
    authMock.can.mockImplementation((code) => code !== 'sp.promoter.relation.read')
    vi.mocked(fetchPartnerAgents).mockResolvedValue(page([agent]))
    vi.mocked(fetchPartnerPromoters).mockResolvedValue(page([promoter]))
    const wrapper = mount(PartnerAgentsView)
    await flushPromises()
    const labels = wrapper.findAll('button').map((button) => button.text())
    expect(labels).not.toContain('归属关系')
    expect(labels).toContain('停用')
    expect(wrapper.text()).toContain('PRO_001')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchPartnerAgents).mockResolvedValue(page([]))
    vi.mocked(fetchPartnerPromoters).mockResolvedValue(page([]))
    const empty = mount(PartnerAgentsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无代理关系')
    expect(empty.text()).toContain('暂无推广员')

    vi.mocked(fetchPartnerAgents).mockRejectedValue(new Error('代理查询失败'))
    const failed = mount(PartnerAgentsView)
    await flushPromises()
    expect(failed.text()).toContain('代理查询失败')
  })
})
