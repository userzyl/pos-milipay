import type { QueryParams } from '@pos-web/request'
import { http } from './instance'

/** 分润单（运行时 snake_case）。 */
export interface ProfitOrder {
  readonly profit_no: string
  readonly tenant_id: string
  readonly period: string
  readonly sp_no: string
  readonly agent_level: number
  readonly base_amount: number
  readonly rate_bp: number
  readonly amount: number
  readonly rule_version: string
  readonly sum_check: number
  readonly status: string
  readonly confirmed_by: string | null
  readonly confirmed_at: string | null
  readonly created_at: string
}

export function fetchProfitOrders(query: QueryParams): Promise<ProfitOrder[]> {
  return http.get<ProfitOrder[]>('/v1/admin/settle/profits', query)
}

export function fetchProfitDetail(tenantId: string, profitNo: string): Promise<ProfitOrder> {
  return http.get<ProfitOrder>('/v1/admin/settle/profits/detail', {
    tenant_id: tenantId,
    profit_no: profitNo
  })
}

/** 分润打款账单：一条分润单对一条账单，账单状态走打款链路。 */
export interface ProfitBillView {
  readonly bill_no: string
  readonly profit_no: string
  readonly tenant_id: string
  readonly amount: number
  readonly pay_channel: string
  readonly status: string
  readonly paid_at: string | null
  readonly fail_reason: string | null
  readonly voucher_no: string | null
}

export function billProfit(
  payload: { tenant_id: string; profit_no: string; pay_channel: string },
  idempotencyKey: string
): Promise<ProfitBillView> {
  return http.post<ProfitBillView>('/v1/admin/settle/profit/bill', payload, { idempotencyKey })
}

export function confirmProfit(
  payload: { tenant_id: string; profit_no: string },
  idempotencyKey: string
): Promise<ProfitOrder> {
  return http.post<ProfitOrder>('/v1/admin/settle/profit/confirm', payload, { idempotencyKey })
}
