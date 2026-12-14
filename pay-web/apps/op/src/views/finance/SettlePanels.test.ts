import { beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount } from '@vue/test-utils'
import SettlePayoutPanel from './SettlePayoutPanel.vue'
import SettleReconPanel from './SettleReconPanel.vue'
import SettleAccountPanel from './SettleAccountPanel.vue'
import SettleInvoicePanel from './SettleInvoicePanel.vue'

const authMock = vi.hoisted(() => ({
  can: vi.fn<(code: string) => boolean>(() => true),
  readonly: false
}))
vi.mock('@/stores/instance', () => ({ session: () => ({ auth: authMock }) }))

vi.mock('@/api/settle', () => ({
  fetchPayouts: vi.fn(),
  createPayout: vi.fn(),
  submitPayout: vi.fn(),
  reviewPayout: vi.fn(),
  markPayoutPaid: vi.fn(),
  markPayoutFailed: vi.fn(),
  fetchReconDiffs: vi.fn(),
  autoCloseReconDiffs: vi.fn(),
  fetchBalances: vi.fn(),
  fetchAccountFlows: vi.fn(),
  fetchInvoices: vi.fn(),
  issueInvoice: vi.fn(),
  postLedgerAdjust: vi.fn(),
  handleReconDiff: vi.fn(),
  createSplit: vi.fn(),
  fetchGuarantee: vi.fn(),
  guaranteeAction: vi.fn()
}))

import {
  autoCloseReconDiffs,
  fetchAccountFlows,
  fetchBalances,
  fetchInvoices,
  fetchPayouts,
  fetchReconDiffs,
  issueInvoice,
  submitPayout
} from '@/api/settle'

const payout = {
  payout_no: 'PO_001',
  settle_no: 'SET_001',
  tenant_id: 't_1',
  amount: 50000,
  payee_account_no: '6222',
  status: 'CREATED',
  reviewer1: null,
  reviewer2: null,
  mch_no: null,
  account_no: null,
  submitted_at: null,
  paid_at: null,
  fail_count: null,
  fail_reason: null
}

const balance = {
  account_no: 'ACC_001',
  tenant_id: 't_1',
  account_type: 'SETTLE',
  currency: 'CNY',
  balance: 120000,
  available: 100000,
  frozen: 20000,
  in_transit: 0,
  last_flow_no: 'FL_001',
  last_check_at: '2026-12-06T10:00:00+08:00'
}

const flow = {
  flow_no: 'FL_001',
  account_no: 'ACC_001',
  tenant_id: 't_1',
  biz_type: 'PAYOUT',
  direction: 'OUT',
  amount: 50000,
  available_before: 150000,
  available_after: 100000,
  frozen_before: 0,
  frozen_after: 0,
  in_transit_before: 0,
  in_transit_after: 0,
  ref_no: 'PO_001',
  reason_code: null,
  operator: 'admin',
  reviewer: null,
  occurred_at: '2026-12-06T10:00:00+08:00'
}

const diff = {
  diff_no: 'DF_001',
  tenant_id: 't_1',
  batch_no: 'RB_001',
  round_no: 1,
  diff_type: 'AMOUNT_MISMATCH',
  pay_no: 'PAY_001',
  channel_trade_no: 'C_001',
  platform_amount: 10000,
  channel_amount: 9900,
  delta: 100,
  owner: 'PLATFORM',
  deadline_at: '2026-12-07T10:00:00+08:00',
  action: null,
  reason_code: null,
  pool_type: 'AMOUNT',
  status: 'OPEN',
  resolution: null,
  evidence_ref: null,
  handler: null,
  closed_at: null,
  auto_ignored: 0,
  ignore_reason_code: null,
  handled_at: null
}

const invoice = {
  invoice_no: 'INV_001',
  tenant_id: 't_1',
  invoice_type: 'NORMAL',
  origin_invoice_no: null,
  scope: 'SETTLE',
  period: '2026-11',
  request_no: 'REQ_001',
  amount: 99400,
  tax_rate_bp: 600,
  tax_amount: 5964,
  buyer_name: '某商户',
  status: 'ISSUED',
  requested_at: '2026-12-01T10:00:00+08:00',
  issued_at: '2026-12-02T10:00:00+08:00',
  delivered_at: null,
  file_ref: 'file_inv_001'
}

function resetAll(): void {
  authMock.can.mockReset()
  authMock.can.mockReturnValue(true)
  authMock.readonly = false
  for (const fn of [
    fetchPayouts,
    fetchReconDiffs,
    fetchBalances,
    fetchAccountFlows,
    fetchInvoices
  ]) {
    vi.mocked(fn).mockReset()
  }
  vi.mocked(fetchReconDiffs).mockResolvedValue([])
  vi.mocked(fetchAccountFlows).mockResolvedValue([])
  vi.mocked(fetchInvoices).mockResolvedValue([])
}

describe('结算与资金四面板', () => {
  beforeEach(resetAll)

  it('划付：状态决定动作，提交带幂等键并刷新', async () => {
    vi.mocked(fetchPayouts).mockResolvedValue([payout])
    vi.mocked(submitPayout).mockResolvedValue(undefined)
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(SettlePayoutPanel)
    await flushPromises()

    const labels = wrapper.findAll('button').map((button) => button.text())
    expect(labels).toContain('提交')
    expect(labels).not.toContain('复核')

    await wrapper
      .findAll('button')
      .find((button) => button.text() === '提交')
      ?.trigger('click')
    await flushPromises()
    expect(vi.mocked(submitPayout)).toHaveBeenCalledTimes(1)
    const [tenantId, payoutNo, key] = vi.mocked(submitPayout).mock.calls[0] ?? []
    expect(tenantId).toBe('t_1')
    expect(payoutNo).toBe('PO_001')
    expect(String(key)).toMatch(/^idem_/)
    expect(vi.mocked(fetchPayouts)).toHaveBeenCalledTimes(2)
  })

  it('划付：无 create 权限时不出现新建入口', async () => {
    authMock.can.mockImplementation((code: string) => code !== 'finance.payout.create')
    vi.mocked(fetchPayouts).mockResolvedValue([])
    const wrapper = mount(SettlePayoutPanel)
    await flushPromises()
    expect(wrapper.text()).not.toContain('新建划付')
    expect(wrapper.text()).toContain('没有划付单')
  })

  it('差异池：无 autoclose 权限隐藏自动终态，有权限时调用并刷新', async () => {
    vi.mocked(fetchReconDiffs).mockResolvedValue([diff])
    authMock.can.mockImplementation((code: string) => code !== 'finance.recon.autoclose')
    const hidden = mount(SettleReconPanel)
    await flushPromises()
    expect(hidden.text()).not.toContain('自动终态')
    expect(hidden.text()).toContain('DF_001')

    authMock.can.mockReturnValue(true)
    vi.mocked(fetchReconDiffs).mockClear()
    vi.mocked(autoCloseReconDiffs).mockResolvedValue(undefined)
    vi.spyOn(window, 'confirm').mockReturnValue(true)
    const wrapper = mount(SettleReconPanel)
    await flushPromises()
    await wrapper
      .findAll('button')
      .find((button) => button.text() === '自动终态')
      ?.trigger('click')
    await flushPromises()
    expect(vi.mocked(autoCloseReconDiffs)).toHaveBeenCalledTimes(1)
    expect(vi.mocked(fetchReconDiffs)).toHaveBeenCalledTimes(2)
  })

  it('账户：余额与流水分视图，串号不混排', async () => {
    vi.mocked(fetchBalances).mockResolvedValue([balance])
    vi.mocked(fetchAccountFlows).mockResolvedValue([flow])
    const wrapper = mount(SettleAccountPanel)
    await flushPromises()
    expect(wrapper.text()).toContain('ACC_001')
    expect(wrapper.text()).not.toContain('FL_001')

    await wrapper
      .findAll('button')
      .find((button) => button.text() === '流水')
      ?.trigger('click')
    await flushPromises()
    expect(wrapper.text()).toContain('FL_001')
    expect(wrapper.text()).toContain('出账')
  })

  it('发票与调账：缺关键字段时不发请求并给出提示', async () => {
    vi.mocked(fetchInvoices).mockResolvedValue([invoice])
    const wrapper = mount(SettleInvoicePanel)
    await flushPromises()
    expect(wrapper.text()).toContain('INV_001')

    await wrapper
      .findAll('button')
      .find((button) => button.text() === '开具发票')
      ?.trigger('click')
    await flushPromises()
    expect(vi.mocked(issueInvoice)).not.toHaveBeenCalled()
    expect(wrapper.text()).toContain('租户、发票号与金额都必须填写')
  })
})
