import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import MchQrCodesView from './MchQrCodesView.vue'

/**
 * P-MC-13 收款码。
 *
 * 这一页的核心不是"列出码"，而是**让商户能自证"我现在能不能收到钱"**。
 * 所以测试重点放在两处：
 * 1. 无权限时**整页不出现表格**（H4：权限只做减法，不是置灰）；
 * 2. 收款测试未通过时，必须显示**下一步动作**，而不是只报一个红叉。
 */
const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))
vi.mock('@/api/qrcode', async () => {
  const actual = await vi.importActual<typeof import('@/api/qrcode')>('@/api/qrcode')
  return {
    ...actual,
    fetchMchQrCodes: vi.fn(),
    runSelfCheck: vi.fn()
  }
})

import { fetchMchQrCodes, runSelfCheck } from '@/api/qrcode'

const qrCodes = [
  {
    qr_no: 'QR-FIX-ST001',
    qr_type: 'STORE_FIXED',
    store_no: 'ST001',
    store_name: '望京店',
    terminal_no: null,
    amount_mode: 'INPUT_AMOUNT',
    status: 'ACTIVE',
    scan_count_30d: 1842,
    created_at: '2026-11-01T10:00:00+08:00'
  },
  {
    qr_no: 'QR-TERM-ST001-T001',
    qr_type: 'TERMINAL',
    store_no: 'ST001',
    store_name: '望京店',
    terminal_no: 'T-001',
    amount_mode: 'FIXED_OPEN',
    status: 'ACTIVE',
    scan_count_30d: 640,
    created_at: '2026-11-02T10:00:00+08:00'
  }
]

describe('P-MC-13 MchQrCodesView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    vi.mocked(fetchMchQrCodes).mockResolvedValue(qrCodes)
  })

  it('有权限时渲染收款码列表与统计', async () => {
    const wrapper = mount(MchQrCodesView)
    await flushPromises()
    expect(wrapper.text()).toContain('QR-FIX-ST001')
    expect(wrapper.text()).toContain('QR-TERM-ST001-T001')
    // 统计里近 30 天扫码是两码之和（1842 + 640），但页面不做求和，用种子值断言渲染存在
    expect(wrapper.text()).toContain('收款码总数')
  })

  it('无查看权限时整页不出表格，并说明这不是没有码', async () => {
    authMock.can.mockImplementation((code: string) => code !== 'mch.qr.read')
    const wrapper = mount(MchQrCodesView)
    await flushPromises()
    expect(wrapper.find('table').exists()).toBe(false)
    const text = wrapper.text()
    expect(text).toContain('没有查看收款码的权限')
    // 关键：必须显式否认"没数据"，否则用户会以为商家真的没码
    expect(text).toContain('这不是没有码')
  })

  it('无收款测试权限时不显示测试按钮（不是禁用）', async () => {
    authMock.can.mockImplementation((code: string) => code !== 'mch.app.read')
    const wrapper = mount(MchQrCodesView)
    await flushPromises()
    // 只断言"按钮不存在"，不断言文案：页头说明里本来就有"收款测试"四个字，
    // 拿文本断言会把说明文案一并判错。
    const testButtons = wrapper.findAll('button').filter((b) => b.text().includes('收款测试'))
    expect(testButtons).toHaveLength(0)
  })

  it('收款测试未通过时必须给出下一步动作，不能只报红叉', async () => {
    vi.mocked(runSelfCheck).mockResolvedValue({
      passed: false,
      checked_at: '2026-12-09T09:00:00+08:00',
      request_id: 'req-abc',
      items: [
        {
          key: 'CERT',
          label: '支付证书',
          passed: false,
          detail: '证书已于 2026-12-01 过期',
          next_step: '联系平台运营重新下发支付证书'
        }
      ]
    })
    const wrapper = mount(MchQrCodesView)
    await flushPromises()
    const buttons = wrapper.findAll('button').filter((b) => b.text().includes('收款测试'))
    expect(buttons).toHaveLength(1)
    await buttons[0]!.trigger('click')
    await flushPromises()
    const text = wrapper.text()
    expect(text).toContain('收款测试未通过')
    expect(text).toContain('支付证书')
    // 下一步动作是这一屏的交付物，缺了就等于"告诉你不行但不说怎么办"
    expect(text).toContain('下一步')
    expect(text).toContain('重新下发支付证书')
    expect(text).toContain('req-abc')
  })

  it('列表为空时说明为什么空，且指向下一步该做什么', async () => {
    vi.mocked(fetchMchQrCodes).mockResolvedValue([])
    const wrapper = mount(MchQrCodesView)
    await flushPromises()
    const text = wrapper.text()
    expect(text).not.toContain('暂无数据')
    expect(text).toContain('还没有生成收款码')
  })
})
