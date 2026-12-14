import { http } from './instance'

/** 商户结算单（运行时 snake_case）。 */
export interface MerchantSettleOrder {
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

/** GET /v1/mch/settlements（mch.settlement.read）；接口返回 List。 */
export function fetchMerchantSettlements(): Promise<MerchantSettleOrder[]> {
  return http.get<MerchantSettleOrder[]>('/v1/mch/settlements')
}

/** GET /v1/mch/settlements/detail（mch.settlement.detail）。 */
export function fetchMerchantSettlementDetail(settleNo: string): Promise<MerchantSettleOrder> {
  return http.get<MerchantSettleOrder>('/v1/mch/settlements/detail', { settle_no: settleNo })
}

/**
 * GET /v1/mch/settlements/{settleNo}/download（mch.settlement.download）。
 *
 * 返回 CSV 原文（BOM + 水印 + 公式注入转义），不走统一信封，因此用 download 通道。
 */
export function downloadMerchantSettlementCsv(settleNo: string): Promise<Blob> {
  return http.download(`/v1/mch/settlements/${encodeURIComponent(settleNo)}/download`)
}
