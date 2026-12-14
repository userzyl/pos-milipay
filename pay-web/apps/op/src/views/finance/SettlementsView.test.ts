import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import SettlementsView from './SettlementsView.vue'

const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/settle', () => ({
  fetchAdminSettlements: vi.fn(),
  fetchAdminSettlementDetail: vi.fn(),
  confirmAdminSettlement: vi.fn(),
  fetchReconBatches: vi.fn(),
  fetchPayouts: vi.fn(),
  createPayout: vi.fn(),
  submitPayout: vi.fn(),
  reviewPayout: vi.fn(),
  markPayoutPaid: vi.fn(),
  markPayoutFailed: vi.fn(),
  fetchReconDiffs: vi.fn(),
  autoCloseReconDiffs: vi.fn(),
  handleReconDiff: vi.fn(),
  fetchBalances: vi.fn(),
  fetchAccountFlows: vi.fn(),
  fetchInvoices: vi.fn(),
  issueInvoice: vi.fn(),
  postLedgerAdjust: vi.fn(),
  createSplit: vi.fn(),
  fetchGuarantee: vi.fn(),
  guaranteeAction: vi.fn()
}))

import { confirmAdminSettlement, fetchAdminSettlements, fetchReconBatches } from '@/api/settle'

const settlement = {
  settle_no: 'SET_001',
  tenant_id: 't_1',
  period: '2026-11',
  cycle: 'MONTH',
  gross: 100000,
  fee: 600,
  refund_amt: 0,
  adjust_amt: 0,
  net: 99400,
  split_amount: 0,
  penalty_and_arrears: 0,
  status: 'CONFIRMED',
  created_at: '2026-12-01T10:00:00+08:00',
  calc_at: null,
  confirmed_by: 'admin',
  paid_at: null
}

const batch = {
  batch_no: 'RB_001',
  channel_code: 'wxpay',
  settle_date: '2026-12-05',
  round_no: 1,
  file_ref: 'file_001',
  file_rows: 10,
  file_amount: 100000,
  platform_cnt: 10,
  platform_amount: 100000,
  matched_cnt: 9,
  diff_cnt: 1,
  platform_only_cnt: 1,
  channel_only_cnt: 0,
  status: 'FINISHED',
  started_at: '2026-12-05T01:00:00+08:00',
  finished_at: '2026-12-05T01:10:00+08:00',
  operator: 'ADMIN'
}

describe('P-OP-07 SettlementsView', () => {
  beforeEach(() => {
    authMock.can.mockReset()
    authMock.can.mockReturnValue(true)
    authMock.readonly = false
    vi.mocked(fetchAdminSettlements).mockReset()
    vi.mocked(confirmAdminSettlement).mockReset()
    vi.mocked(fetchReconBatches).mockReset()
    vi.mocked(fetchReconBatches).mockResolvedValue([])
  })

  it('只读渲染结算单与净额', async () => {
    vi.mocked(fetchAdminSettlements).mockResolvedValue([settlement])
    const wrapper = mount(SettlementsView)
    await flushPromises()
    expect(wrapper.text()).toContain('SET_001')
    expect(wrapper.text()).toContain('994.00')
    expect(wrapper.text()).toContain('只读浏览')
  })

  it('空态与错误态', async () => {
    vi.mocked(fetchAdminSettlements).mockResolvedValue([])
    const empty = mount(SettlementsView)
    await flushPromises()
    expect(empty.text()).toContain('暂无结算单')

    vi.mocked(fetchAdminSettlements).mockRejectedValue(new Error('结算查询失败'))
    const failed = mount(SettlementsView)
    await flushPromises()
    expect(failed.text()).toContain('结算查询失败')
  })

  it('无页面权限显示无访问权限', async () => {
    authMock.can.mockReturnValue(false)
    vi.mocked(fetchAdminSettlements).mockResolvedValue([settlement])
    const wrapper = mount(SettlementsView)
    await flushPromises()
    expect(wrapper.text()).toContain('无访问权限')
  })

  it('对账批次只读展示，权限不足时整块隐藏', async () => {
    vi.mocked(fetchAdminSettlements).mockResolvedValue([settlement])
    vi.mocked(fetchReconBatches).mockResolvedValue([{ ...batch }])
    const wrapper = mount(SettlementsView)
    await flushPromises()
    expect(wrapper.text()).toContain('对账批次')
    expect(wrapper.text()).toContain('RB_001')
    expect(wrapper.text()).toContain('1,000.00')

    vi.mocked(fetchReconBatches).mockClear()
    authMock.can.mockImplementation((code: string) => code !== 'finance.recon.read')
    const hidden = mount(SettlementsView)
    await flushPromises()
    expect(hidden.find('.recon').exists()).toBe(false)
    expect(vi.mocked(fetchReconBatches)).not.toHaveBeenCalled()
  })

  it('CALCULATED 才显示确认，提交带幂等键并刷新列表', async () => {
    vi.mocked(fetchAdminSettlements).mockResolvedValue([{ ...settlement, status: 'CALCULATED' }])
    vi.mocked(confirmAdminSettlement).mockResolvedValue({ ...settlement, status: 'CONFIRMED' })
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(SettlementsView)
    await flushPromises()
    const confirmButton = wrapper.findAll('button').find((button) => button.text() === '确认')
    expect(confirmButton).toBeTruthy()
    await confirmButton?.trigger('click')
    await flushPromises()

    expect(vi.mocked(confirmAdminSettlement)).toHaveBeenCalledTimes(1)
    const [payload, idempotencyKey] = vi.mocked(confirmAdminSettlement).mock.calls[0] ?? []
    expect(payload).toEqual({ tenant_id: 't_1', settle_no: 'SET_001' })
    expect(String(idempotencyKey)).toMatch(/^idem_/)
    expect(vi.mocked(fetchAdminSettlements)).toHaveBeenCalledTimes(2)
  })

  it('CONFIRMED 状态、无权限或只读态均隐藏确认', async () => {
    vi.mocked(fetchAdminSettlements).mockResolvedValue([settlement])
    const confirmed = mount(SettlementsView)
    await flushPromises()
    expect(confirmed.findAll('button').map((button) => button.text())).not.toContain('确认')

    vi.mocked(fetchAdminSettlements).mockResolvedValue([{ ...settlement, status: 'CALCULATED' }])
    authMock.can.mockImplementation((code: string) => code !== 'finance.settlement.confirm')
    const limited = mount(SettlementsView)
    await flushPromises()
    expect(limited.findAll('button').map((button) => button.text())).not.toContain('确认')

    authMock.can.mockReturnValue(true)
    authMock.readonly = true
    const readonlyWrapper = mount(SettlementsView)
    await flushPromises()
    expect(readonlyWrapper.findAll('button').map((button) => button.text())).not.toContain('确认')
  })
})
