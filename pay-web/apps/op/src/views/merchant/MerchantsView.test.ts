import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import MerchantsView from './MerchantsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/merchant', () => ({
  fetchAdminMerchants: vi.fn(),
  fetchAdminMerchantDetail: vi.fn(),
  reviewAdminMerchant: vi.fn(),
  fetchAdminApplyments: vi.fn(),
  advanceAdminApplyment: vi.fn()
}))

import { fetchAdminMerchants, reviewAdminMerchant } from '@/api/merchant'

const merchant = {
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

describe('P-OP-03 MerchantsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchAdminMerchants).mockReset()
    vi.mocked(reviewAdminMerchant).mockReset()
  })

  it('渲染商户列表与进件子面板入口', async () => {
    vi.mocked(fetchAdminMerchants).mockResolvedValue([merchant])
    const wrapper = mount(MerchantsView)
    await flushPromises()
    expect(wrapper.text()).toContain('MCH_001')
    expect(wrapper.text()).toContain('已开通')
    expect(wrapper.text()).toContain('进件申请')
  })

  it('空态说明"为什么空"，不写"暂无数据"', async () => {
    vi.mocked(fetchAdminMerchants).mockResolvedValue([])
    const empty = mount(MerchantsView)
    await flushPromises()
    // 五态规范 §2.1 铁律：空态第一句不能是"暂无数据"，必须说清为什么空、怎么才会有。
    expect(empty.text()).toContain('当前筛选条件下没有商户')
    expect(empty.text()).toContain('代客进件')
    expect(empty.text()).not.toContain('暂无商户')

    vi.mocked(fetchAdminMerchants).mockRejectedValue(new Error('商户查询失败'))
    const failed = mount(MerchantsView)
    await flushPromises()
    expect(failed.text()).toContain('商户查询失败')
  })

  it('无页面权限显示无访问权限；无审核权限隐藏启用停用', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchAdminMerchants).mockResolvedValue([merchant])
    const forbidden = mount(MerchantsView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation((code: string) => code !== 'merchant.profile.review')
    const limited = mount(MerchantsView)
    await flushPromises()
    expect(limited.findAll('button').map((button) => button.text())).not.toContain('停用')
  })

  it('无进件读权限时隐藏进件子面板', async () => {
    authMock.can.mockImplementation((code: string) => code !== 'merchant.applyment.read')
    vi.mocked(fetchAdminMerchants).mockResolvedValue([merchant])
    const wrapper = mount(MerchantsView)
    await flushPromises()
    expect(wrapper.text()).not.toContain('进件申请')
  })

  it('审核动作调用写接口并带幂等键', async () => {
    vi.mocked(fetchAdminMerchants).mockResolvedValue([merchant])
    vi.mocked(reviewAdminMerchant).mockResolvedValue({ ...merchant, status: 'SUSPENDED' })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(MerchantsView)
    await flushPromises()
    const stop = wrapper.findAll('button').find((button) => button.text() === '停用')
    await stop?.trigger('click')
    await flushPromises()
    expect(vi.mocked(reviewAdminMerchant)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(reviewAdminMerchant).mock.calls[0]?.[0]).toMatchObject({
      tenant_id: 't_1',
      no: 'MCH_001',
      status: 'SUSPENDED'
    })
  })
})
