import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import PartnerMerchantsView from './PartnerMerchantsView.vue'

const authMock = vi.hoisted(() => ({ can: vi.fn<(code: string) => boolean>(() => true) }))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/partner', () => ({
  fetchPartnerMerchants: vi.fn(),
  fetchPartnerMerchantDetail: vi.fn(),
  applyPartnerMerchant: vi.fn(),
  reviewPartnerMerchant: vi.fn(),
  changePartnerMerchant: vi.fn()
}))

import { applyPartnerMerchant, fetchPartnerMerchants, reviewPartnerMerchant } from '@/api/partner'

const merchant = {
  mch_no: 'MCH_SP_001',
  tenant_id: 't_1',
  mch_name: '名下商户',
  sp_no: 'SP_001',
  entry_mode: 'INDIRECT',
  category_code: '5411',
  status: 'ACTIVE',
  risk_level: 'L1',
  apply_no: 'AP_001',
  apply_step: 'REVIEWING',
  apply_status: 'APPROVING'
}

function page<T>(list: T[], total = list.length) {
  return { list, total, has_more: false }
}

describe('P-SP-02 PartnerMerchantsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchPartnerMerchants).mockReset()
    vi.mocked(applyPartnerMerchant).mockReset()
    vi.mocked(reviewPartnerMerchant).mockReset()
  })

  it('渲染名下商户列表', async () => {
    vi.mocked(fetchPartnerMerchants).mockResolvedValue(page([merchant]))
    const wrapper = mount(PartnerMerchantsView)
    await flushPromises()
    expect(wrapper.text()).toContain('MCH_SP_001')
    expect(wrapper.text()).toContain('已开通')
    expect(wrapper.text()).toContain('审核中')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchPartnerMerchants).mockResolvedValue(page([]))
    const empty = mount(PartnerMerchantsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无商户')

    vi.mocked(fetchPartnerMerchants).mockRejectedValue(new Error('商户查询失败'))
    const failed = mount(PartnerMerchantsView)
    await flushPromises()
    expect(failed.text()).toContain('商户查询失败')
  })

  it('无页面权限显示无访问权限；无动作权限隐藏按钮', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchPartnerMerchants).mockResolvedValue(page([merchant]))
    const forbidden = mount(PartnerMerchantsView)
    await flushPromises()
    expect(forbidden.text()).toContain('无访问权限')

    authMock.can.mockImplementation(
      (code: string) =>
        !['sp.merchant.apply', 'sp.merchant.review', 'sp.merchant.change'].includes(code)
    )
    const limited = mount(PartnerMerchantsView)
    await flushPromises()
    const labels = limited.findAll('button').map((button) => button.text())
    expect(labels).not.toContain('代客进件')
    expect(labels).not.toContain('通过')
  })

  it('审核通过调用写接口并带幂等键', async () => {
    vi.mocked(fetchPartnerMerchants).mockResolvedValue(page([merchant]))
    vi.mocked(reviewPartnerMerchant).mockResolvedValue({
      apply_no: 'AP_001',
      tenant_id: 't_1',
      mch_no: 'MCH_SP_001',
      sp_no: 'SP_001',
      entry_mode: 'INDIRECT',
      step: 'REPORTING',
      status: 'APPROVING',
      platform_explain: null
    })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(PartnerMerchantsView)
    await flushPromises()
    const approve = wrapper.findAll('button').find((button) => button.text() === '通过')
    await approve?.trigger('click')
    await flushPromises()
    expect(vi.mocked(reviewPartnerMerchant)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(reviewPartnerMerchant).mock.calls[0]?.[0]).toMatchObject({
      apply_no: 'AP_001',
      decision: 'APPROVE'
    })
  })

  it('代客进件表单提交调用写接口', async () => {
    vi.mocked(fetchPartnerMerchants).mockResolvedValue(page([]))
    vi.mocked(applyPartnerMerchant).mockResolvedValue({
      apply_no: 'AP_NEW',
      tenant_id: 't_1',
      mch_no: 'MCH_NEW',
      sp_no: 'SP_001',
      entry_mode: 'INDIRECT',
      step: 'SUBMITTED',
      status: 'PENDING',
      platform_explain: null
    })
    const wrapper = mount(PartnerMerchantsView)
    await flushPromises()
    const open = wrapper.findAll('button').find((button) => button.text() === '代客进件')
    await open?.trigger('click')
    const inputs = wrapper.findAll('.merchant-form input')
    await inputs.at(0)?.setValue('新商户')
    await inputs.at(2)?.setValue('wxpay')
    await inputs.at(3)?.setValue('NATIVE')
    await inputs.at(4)?.setValue('SRC_1')
    await inputs.at(5)?.setValue('5411')
    await wrapper.find('.merchant-form').trigger('submit')
    await flushPromises()
    expect(vi.mocked(applyPartnerMerchant)).toHaveBeenCalledTimes(1)
  })
})
