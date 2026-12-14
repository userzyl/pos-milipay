import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import { http } from '@/api/instance'
import PartnerDeactivateView from './PartnerDeactivateView.vue'

/**
 * P-SP-11 商户停用申请（需求 §6.13.2、AUD-18）。
 *
 * 这里用 http.post 的 spy 而不是 mock partner-ext：要卡住的是**真实契约**——
 * 路径必须是 /v1/partner/merchants/status（不是 /deactivate-apply），
 * body 必须是 OpenRequest 七字段（不是旧的 mch_no/in_transit_confirmed）。
 */
const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/partner', () => ({ fetchPartnerMerchants: vi.fn() }))

import { fetchPartnerMerchants } from '@/api/partner'

const postSpy = vi.spyOn(http, 'post')

const merchants = {
  list: [
    {
      mch_no: 'M202600002',
      tenant_id: 't201',
      mch_name: '李四奶茶店',
      sp_no: 'SP20260001',
      entry_mode: 'INDIRECT',
      category_code: '5814',
      status: 'ACTIVE',
      risk_level: 'MEDIUM',
      apply_no: null,
      apply_step: null,
      apply_status: null
    }
  ],
  total: 1,
  has_more: false
}

const OPEN_RESULT = {
  op_no: 'DO202612080001',
  subject_type: 'MCH',
  deactivate_type: 'SUSPEND',
  tenant_id: 't201',
  subject_no: 'M202600002',
  stage: 1,
  status: 'DRAFT',
  reason_code: 'LICENSE_INVALID',
  submitter: 'sp.a.admin',
  approver: null,
  reviewer: null,
  frozen_at: null,
  inflight_owner_ok: false,
  combine_closed: false,
  settlement_cleared: false,
  approval_no: null
}

describe('P-SP-11 PartnerDeactivateView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchPartnerMerchants).mockResolvedValue(merchants as never)
    postSpy.mockReset()
    postSpy.mockResolvedValue(OPEN_RESULT as never)
  })

  async function selectMerchant(wrapper: ReturnType<typeof mount>): Promise<void> {
    await wrapper.find('select').setValue('M202600002')
    await flushPromises()
  }

  async function fillValid(wrapper: ReturnType<typeof mount>): Promise<void> {
    await selectMerchant(wrapper)
    const selects = wrapper.findAll('select')
    // ① 商户选择是第一个 select，② 原因码是第二个
    await selects[1]!.setValue('LICENSE_INVALID')
    await wrapper.find('textarea').setValue('商户营业执照已注销，需停止收款并走注销流程')
    await wrapper.find('input[type="checkbox"]').setValue(true)
    await flushPromises()
  }

  it('无权限时不出申请表单，并说明不是功能缺失', async () => {
    authMock.can.mockImplementation((code: string) => code !== 'sp.merchant.deactivate')
    const wrapper = mount(PartnerDeactivateView)
    await flushPromises()
    const text = wrapper.text()
    expect(text).toContain('没有提交商户停用申请的权限')
    expect(text).toContain('这不是功能缺失')
    expect(wrapper.find('select').exists()).toBe(false)
  })

  it('常驻显示人工核对清单与保留四项能力，且不展示伪造数值', async () => {
    const wrapper = mount(PartnerDeactivateView)
    await flushPromises()
    await selectMerchant(wrapper)
    const text = wrapper.text()
    expect(text).toContain('申请前须人工核对影响面')
    expect(text).toContain('在途交易')
    expect(text).toContain('未结退款')
    expect(text).toContain('待结算')
    expect(text).toContain('绑定关系')
    expect(text).toContain('没有「停用影响面」的自动预览接口')
    expect(text).toContain('停用后仍保留的能力')
    expect(text).toContain('退款')
    // 旧预览的伪造金额不应出现
    expect(text).not.toContain('9805.60')
  })

  it('未勾选人工核对确认，提交按钮保持禁用', async () => {
    const wrapper = mount(PartnerDeactivateView)
    await flushPromises()
    await selectMerchant(wrapper)
    await wrapper.findAll('select')[1]!.setValue('LICENSE_INVALID')
    await wrapper.find('textarea').setValue('商户营业执照已注销，需停止收款并走注销流程')
    await flushPromises()
    const submit = wrapper.findAll('button').find((b) => b.text().includes('提交停用申请'))
    expect(submit).toBeTruthy()
    expect(submit!.attributes('disabled')).toBeDefined()
  })

  it('未选原因码时禁止提交', async () => {
    const wrapper = mount(PartnerDeactivateView)
    await flushPromises()
    await selectMerchant(wrapper)
    await wrapper.find('textarea').setValue('商户营业执照已注销，需停止收款并走注销流程')
    await wrapper.find('input[type="checkbox"]').setValue(true)
    await flushPromises()
    const submit = wrapper.findAll('button').find((b) => b.text().includes('提交停用申请'))
    expect(submit!.attributes('disabled')).toBeDefined()
  })

  it('按 OpenRequest 七字段 POST 到 /v1/partner/merchants/status，并显示申请单号', async () => {
    const wrapper = mount(PartnerDeactivateView)
    await flushPromises()
    await fillValid(wrapper)

    const submit = wrapper.findAll('button').find((b) => b.text().includes('提交停用申请'))
    expect(submit!.attributes('disabled')).toBeUndefined()
    await submit!.trigger('click')
    await flushPromises()

    expect(postSpy).toHaveBeenCalledTimes(1)
    const [path, body, options] = postSpy.mock.calls[0]!
    // 精确路径：不是旧的 /deactivate-apply
    expect(path).toBe('/v1/partner/merchants/status')
    // 精确 body：OpenRequest 七字段，无旧字段
    expect(body).toEqual({
      subject_type: 'MCH',
      deactivate_type: 'SUSPEND',
      tenant_id: 't201',
      subject_no: 'M202600002',
      reason_code: 'LICENSE_INVALID',
      reason: '商户营业执照已注销，需停止收款并走注销流程',
      approval_no: null
    })
    expect(Object.keys(body as object)).toHaveLength(7)
    // 幂等键必须存在，否则重试会重复建单
    expect((options as { idempotencyKey?: string })?.idempotencyKey).toBeTruthy()
    expect(wrapper.text()).toContain('DO202612080001')
  })

  it('原因少于 5 字时禁止提交（写清"为什么停"是审批依据）', async () => {
    const wrapper = mount(PartnerDeactivateView)
    await flushPromises()
    await selectMerchant(wrapper)
    await wrapper.findAll('select')[1]!.setValue('OTHER')
    await wrapper.find('textarea').setValue('不想做了')
    await wrapper.find('input[type="checkbox"]').setValue(true)
    await flushPromises()
    const submit = wrapper.findAll('button').find((b) => b.text().includes('提交停用申请'))
    expect(submit!.attributes('disabled')).toBeDefined()
    expect(postSpy).not.toHaveBeenCalled()
  })
})
