import { http } from './instance'

/** 商户退款单（运行时 snake_case）。 */
export interface MerchantRefundView {
  readonly refund_no: string
  readonly out_refund_no: string
  readonly pay_no: string
  readonly amount: number
  readonly refundable_before: number
  readonly refundable_after: number | null
  readonly status: string
  readonly channel_refund_no: string | null
}

export interface RefundApplyPayload {
  readonly pay_no: string
  readonly out_refund_no: string
  readonly amount: number
  readonly reason_code?: string
}

/** GET /v1/mch/refunds（mch.refund.read）；接口返回 List，支持状态/支付单号筛选。 */
export function fetchMerchantRefunds(query?: {
  status?: string
  pay_no?: string
}): Promise<MerchantRefundView[]> {
  return http.get<MerchantRefundView[]>('/v1/mch/refunds', query)
}

/** GET /v1/mch/refunds/detail（mch.refund.detail）。 */
export function fetchMerchantRefundDetail(refundNo: string): Promise<MerchantRefundView> {
  return http.get<MerchantRefundView>('/v1/mch/refunds/detail', { refund_no: refundNo })
}

/** POST /v1/mch/refunds（mch.refund.apply）。 */
export function applyMerchantRefund(
  payload: RefundApplyPayload,
  idempotencyKey: string
): Promise<MerchantRefundView> {
  return http.post<MerchantRefundView>('/v1/mch/refunds', payload, { idempotencyKey })
}

/** POST /v1/mch/refunds/approve（mch.refund.approve）。 */
export function approveMerchantRefund(
  refundNo: string,
  idempotencyKey: string
): Promise<MerchantRefundView> {
  return http.post<MerchantRefundView>(
    '/v1/mch/refunds/approve',
    { refund_no: refundNo },
    { idempotencyKey }
  )
}

/** POST /v1/mch/refunds/execute（mch.refund.execute）。 */
export function executeMerchantRefund(
  refundNo: string,
  idempotencyKey: string
): Promise<MerchantRefundView> {
  return http.post<MerchantRefundView>(
    '/v1/mch/refunds/execute',
    { refund_no: refundNo },
    { idempotencyKey }
  )
}
