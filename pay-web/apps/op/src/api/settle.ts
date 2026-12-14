import type { QueryParams } from '@pos-web/request'
import { http } from './instance'

/** 平台结算单（运行时 snake_case）。 */
export interface AdminSettleOrder {
  readonly settle_no: string
  readonly tenant_id: string
  readonly period: string
  readonly cycle: string
  readonly gross: number
  readonly fee: number
  readonly refund_amt: number
  readonly adjust_amt: number
  readonly net: number
  readonly split_amount: number
  readonly penalty_and_arrears: number
  readonly status: string
  readonly created_at: string
  readonly calc_at: string | null
  readonly confirmed_by: string | null
  readonly paid_at: string | null
}

/** GET /v1/admin/settle/orders（finance.settlement.read）；接口返回 List，不分页。 */
export function fetchAdminSettlements(query: QueryParams): Promise<AdminSettleOrder[]> {
  return http.get<AdminSettleOrder[]>('/v1/admin/settle/orders', query)
}

/** GET /v1/admin/settle/orders/detail（finance.settlement.detail）。 */
export function fetchAdminSettlementDetail(
  tenantId: string,
  settleNo: string
): Promise<AdminSettleOrder> {
  return http.get<AdminSettleOrder>('/v1/admin/settle/orders/detail', {
    tenant_id: tenantId,
    settle_no: settleNo
  })
}

/** 确认结算请求体（SettleConfirmRequest，运行时 snake_case）。 */
export interface ConfirmSettlementPayload {
  readonly tenant_id: string
  readonly settle_no: string
}

/**
 * POST /v1/admin/settle/orders/confirm（finance.settlement.confirm）。
 * 后端仅允许 CALCULATED → CONFIRMED，页面需先按状态裁剪入口。
 */
export function confirmAdminSettlement(
  payload: ConfirmSettlementPayload,
  idempotencyKey: string
): Promise<AdminSettleOrder> {
  return http.post<AdminSettleOrder>('/v1/admin/settle/orders/confirm', payload, { idempotencyKey })
}

/**
 * 结算单生成（§10.3 第一段）：生成 → 复核 → 划付。
 *
 * 之前只有 `confirmAdminSettlement`（复核），**没有生成入口**——
 * 意味着系统里只能确认别人已经造好的结算单，资金链断在第一天。
 *
 * 生成前置校验（需求原文"不通过即阻断并给原因"）：
 * 1. 渠道对账必须已完成（未完成对账不得出结算单，原文明确）；
 * 2. 只结可结算金额：争议冻结、在途、待对账、已挂账差异一律不进；
 * 3. 达到最低结算额（未达则不出单，避免产生大量小额划付）。
 *
 * 计日基准：D=交易日，D1=交易次日；T=批次对账完成日，T+1=对账完成次日。
 * 两者分离时以较晚者为准，所以 `cycle` 必须显式传入，不允许后端替用户猜。
 */
export type SettleCycle = 'D0' | 'D1' | 'T1' | 'TN'

export interface SettleGeneratePayload {
  readonly tenant_id: string
  readonly period: string
  readonly cycle: SettleCycle
  /** T+N 的 N，仅 cycle='TN' 时有意义；其他周期必须为空。 */
  readonly cycle_n?: number | null
}

/** 生成前置校验的单项结果：不通过时必须能说清"差什么"。 */
export interface SettlePrecheckItem {
  readonly key: string
  readonly label: string
  readonly passed: boolean
  readonly detail: string
}

export interface SettleGenerateResult {
  readonly settle_no: string | null
  readonly status: string
  readonly prechecks: readonly SettlePrecheckItem[]
  readonly blocked: boolean
  readonly block_reason: string
}

export function generateAdminSettlement(
  payload: SettleGeneratePayload,
  idempotencyKey: string
): Promise<SettleGenerateResult> {
  return http.post<SettleGenerateResult>('/v1/admin/settle/orders/calculate', payload, {
    idempotencyKey
  })
}

/** 结算周期标签：界面必须写清计日基准，不能只写 "D1" 让人猜。 */
export const SETTLE_CYCLE_LABEL: Readonly<Record<SettleCycle, string>> = {
  D0: 'D0 当日结算（交易日当天）',
  D1: 'D1 交易次日结算',
  T1: 'T+1 对账完成次日结算',
  TN: 'T+N 对账完成后第 N 日结算'
}

/** 对账批次（ReconBatchVO，运行时 snake_case；GET 返回 List，不分页）。 */
export interface ReconBatchView {
  readonly batch_no: string
  readonly channel_code: string
  readonly settle_date: string
  readonly round_no: number
  readonly file_ref: string | null
  readonly file_rows: number
  readonly file_amount: number
  readonly platform_cnt: number
  readonly platform_amount: number
  readonly matched_cnt: number
  readonly diff_cnt: number
  readonly platform_only_cnt: number
  readonly channel_only_cnt: number
  readonly status: string
  readonly started_at: string | null
  readonly finished_at: string | null
  readonly operator: string | null
}

/** GET /v1/admin/recon/batches（finance.recon.read）。 */
export function fetchReconBatches(): Promise<ReconBatchView[]> {
  return http.get<ReconBatchView[]>('/v1/admin/recon/batches')
}

/* ------------------------------------------------------------------ *
 * 划付 / 差异池 / 账户余额与流水 / 发票 / 调账（08 §3 ⑦、10–11）
 * 金额字段一律是分；页面只做展示，不做四则运算。
 * ------------------------------------------------------------------ */

/** 划付单（PayoutOrderPO）：四段推进 CREATED → SUBMITTED → REVIEWED → PAID/FAILED。 */
export interface PayoutOrder {
  readonly payout_no: string
  readonly settle_no: string | null
  readonly tenant_id: string
  readonly amount: number
  readonly payee_account_no: string | null
  readonly status: string
  readonly reviewer1: string | null
  readonly reviewer2: string | null
  readonly mch_no: string | null
  readonly account_no: string | null
  readonly submitted_at: string | null
  readonly paid_at: string | null
  readonly fail_count: number | null
  readonly fail_reason: string | null
}

export function fetchPayouts(query: QueryParams): Promise<PayoutOrder[]> {
  return http.get<PayoutOrder[]>('/v1/admin/settle/payouts', query)
}

export interface PayoutCreateDraft {
  readonly tenant_id: string
  readonly settle_no: string
  readonly amount: number
  readonly payee_account_no: string
  readonly mch_no?: string
  readonly account_no?: string
}

export function createPayout(draft: PayoutCreateDraft, idempotencyKey: string): Promise<void> {
  return http.post<void>('/v1/admin/settle/payouts/create', draft, { idempotencyKey })
}

export function submitPayout(
  tenantId: string,
  payoutNo: string,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>(
    '/v1/admin/settle/payouts/submit',
    { tenant_id: tenantId, payout_no: payoutNo },
    { idempotencyKey }
  )
}

export function reviewPayout(
  tenantId: string,
  payoutNo: string,
  reviewer2: string,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>(
    '/v1/admin/settle/payouts/review',
    { tenant_id: tenantId, payout_no: payoutNo, reviewer2 },
    { idempotencyKey }
  )
}

export function markPayoutPaid(
  tenantId: string,
  payoutNo: string,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>(
    '/v1/admin/settle/payouts/paid',
    { tenant_id: tenantId, payout_no: payoutNo },
    { idempotencyKey }
  )
}

export function markPayoutFailed(
  tenantId: string,
  payoutNo: string,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>(
    '/v1/admin/settle/payouts/failed',
    { tenant_id: tenantId, payout_no: payoutNo },
    { idempotencyKey }
  )
}

/** 对账差异（ReconDiffPO）：deadline_at 到期必须落终态，pool_type 区分三个池。 */
export interface ReconDiff {
  readonly diff_no: string
  readonly tenant_id: string
  readonly batch_no: string
  readonly round_no: number | null
  readonly diff_type: string | null
  readonly pay_no: string | null
  readonly channel_trade_no: string | null
  readonly platform_amount: number | null
  readonly channel_amount: number | null
  readonly delta: number | null
  readonly owner: string | null
  readonly deadline_at: string | null
  readonly action: string | null
  readonly reason_code: string | null
  readonly pool_type: string | null
  readonly status: string
  readonly resolution: string | null
  readonly evidence_ref: string | null
  readonly handler: string | null
  readonly closed_at: string | null
  readonly auto_ignored: number | null
  readonly ignore_reason_code: string | null
  readonly handled_at: string | null
}

export function fetchReconDiffs(query: QueryParams): Promise<ReconDiff[]> {
  return http.get<ReconDiff[]>('/v1/admin/recon/diffs', query)
}

export function autoCloseReconDiffs(idempotencyKey: string): Promise<void> {
  return http.post<void>('/v1/admin/recon/auto-close', {}, { idempotencyKey })
}

/** 对账差异处置：SUPPLEMENT / HOLD / WRITE_OFF / IGNORE / TRANSFER_MANUAL。 */
export interface ReconDiffHandleDraft {
  readonly diff_no: string
  readonly action: string
  readonly reason_code?: string
  readonly evidence_ref?: string
  readonly reviewer?: string
  readonly amount_fen?: number
}

export function handleReconDiff(
  draft: ReconDiffHandleDraft,
  idempotencyKey: string
): Promise<ReconDiff> {
  return http.post<ReconDiff>('/v1/admin/recon/diffs/handle', draft, { idempotencyKey })
}

/** 分账：一次请求可提交多接收方；金额与比例二选一。 */
export interface SplitShareDraft {
  readonly receiver_no: string
  readonly amount_fen: number
  readonly ratio_bp?: number
}

export interface SplitApplyDraft {
  readonly tenant_id: string
  readonly pay_no: string
  readonly out_split_no: string
  readonly shares: readonly SplitShareDraft[]
}

export interface SplitOrderRecord {
  readonly split_no: string
  readonly tenant_id: string
  readonly pay_no: string
  readonly receiver_no: string
  readonly amount: number
  readonly status: string
}

export function createSplit(
  draft: SplitApplyDraft,
  idempotencyKey: string
): Promise<SplitOrderRecord[]> {
  return http.post<SplitOrderRecord[]>('/v1/admin/settle/split', draft, { idempotencyKey })
}

/** 保证金台账（FIN-09）：可用/冻结/已扣/缺口。 */
export interface GuaranteeView {
  readonly amount: number
  readonly frozen: number
  readonly deducted: number
  readonly refunded: number
  readonly available: number
  readonly required: number
  readonly shortfall: number
}

export interface GuaranteeFlowRecord {
  readonly flow_no: string
  readonly tenant_id: string
  readonly sp_no: string
  readonly biz_type: string
  readonly amount_fen: number
  readonly balance_after_fen: number
  readonly ref_no: string | null
  readonly approval_no: string | null
  readonly operator: string
}

export function fetchGuarantee(tenantId: string, spNo: string): Promise<GuaranteeView> {
  return http.get<GuaranteeView>('/v1/admin/mch/guarantee', {
    tenant_id: tenantId,
    sp_no: spNo
  })
}

export function guaranteeAction(
  action: 'pay' | 'freeze' | 'deduct' | 'refund',
  draft: {
    readonly tenant_id: string
    readonly sp_no: string
    readonly amount_fen: number
    readonly ref_no?: string
    readonly approval_no?: string
  },
  idempotencyKey: string
): Promise<GuaranteeFlowRecord> {
  return http.post<GuaranteeFlowRecord>(
    `/v1/admin/mch/guarantee/${action}`,
    draft,
    { idempotencyKey }
  )
}

/** 账户余额（AccountBalancePO）。 */
export interface AccountBalance {
  readonly account_no: string
  readonly tenant_id: string | null
  readonly account_type: string | null
  readonly currency: string | null
  readonly balance: number | null
  readonly available: number | null
  readonly frozen: number | null
  readonly in_transit: number | null
  readonly last_flow_no: string | null
  readonly last_check_at: string | null
}

export function fetchBalances(query: QueryParams): Promise<AccountBalance[]> {
  return http.get<AccountBalance[]>('/v1/admin/settle/balances', query)
}

/** 余额流水（AccountFlowPO）：前后余额都给，方便对平。 */
export interface AccountFlow {
  readonly flow_no: string
  readonly account_no: string
  readonly tenant_id: string | null
  readonly biz_type: string | null
  readonly direction: string | null
  readonly amount: number | null
  readonly available_before: number | null
  readonly available_after: number | null
  readonly frozen_before: number | null
  readonly frozen_after: number | null
  readonly in_transit_before: number | null
  readonly in_transit_after: number | null
  readonly ref_no: string | null
  readonly reason_code: string | null
  readonly operator: string | null
  readonly reviewer: string | null
  readonly occurred_at: string | null
}

export function fetchAccountFlows(query: QueryParams): Promise<AccountFlow[]> {
  return http.get<AccountFlow[]>('/v1/admin/settle/flows', query)
}

/** 发票（InvoicePO）。 */
export interface InvoiceRecord {
  readonly invoice_no: string
  readonly tenant_id: string | null
  readonly invoice_type: string | null
  readonly origin_invoice_no: string | null
  readonly scope: string | null
  readonly period: string | null
  readonly request_no: string | null
  readonly amount: number | null
  readonly tax_rate_bp: number | null
  readonly tax_amount: number | null
  readonly buyer_name: string | null
  readonly status: string
  readonly requested_at: string | null
  readonly issued_at: string | null
  readonly delivered_at: string | null
  readonly file_ref: string | null
}

export function fetchInvoices(query: QueryParams): Promise<InvoiceRecord[]> {
  return http.get<InvoiceRecord[]>('/v1/admin/settle/invoices', query)
}

export interface InvoiceIssueDraft {
  readonly tenant_id: string
  readonly invoice_no: string
  readonly invoice_type: string
  readonly origin_invoice_no?: string
  readonly scope: string
  readonly period: string
  readonly amount: number
  readonly tax_rate_bp: number
  readonly buyer_name: string
}

export function issueInvoice(draft: InvoiceIssueDraft, idempotencyKey: string): Promise<void> {
  return http.post<void>('/v1/admin/settle/invoice', draft, { idempotencyKey })
}

/**
 * 调账分录（LedgerPostRequest）：必须给原因码与复核人。
 *
 * 三处易错点，任一错都必然被后端拒绝（§11.5）：
 * 1. `direction` 只接受 **IN / OUT**（借贷方向由科目决定，不是 DEBIT/CREDIT）；
 * 2. 金额字段是 **`amount_fen`**（整数分），不是 `amount`；
 * 3. 每条分录必须有 **`account_code`**（科目代码），后端据此校验借贷平衡。
 *
 * 为什么把注释写在这里：这组字段名与后端 `LedgerService` 直接对应，
 * 前端单方面"猜"一个名字不会报错，只会在提交时 400，
 * 而且错误信息是"科目代码为空"，很难联想到是字段名问题。
 */
export type LedgerDirection = 'IN' | 'OUT'

export interface LedgerLegDraft {
  readonly account_no: string
  readonly account_code: string
  readonly direction: LedgerDirection
  readonly amount_fen: number
}

export interface LedgerPostDraft {
  readonly tenant_id: string
  readonly legs: readonly LedgerLegDraft[]
  readonly adjust_no: string
  readonly reason_code: string
  readonly reviewer: string
}

export function postLedgerAdjust(draft: LedgerPostDraft, idempotencyKey: string): Promise<void> {
  return http.post<void>('/v1/admin/settle/ledger/post', draft, { idempotencyKey })
}
