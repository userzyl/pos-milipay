import type { PageResult, QueryParams } from '@pos-web/request'
import { http } from './instance'

/** 商户交易单（运行时 snake_case）。 */
export interface MerchantOrderView {
  readonly pay_no: string
  readonly out_trade_no: string
  readonly mch_no: string
  readonly app_id: string
  readonly scene: string
  readonly amount: number
  readonly fee: number
  readonly paid_amount: number | null
  readonly channel_code: string
  readonly source_no: string
  readonly status: string
  readonly channel_status: string
  readonly expire_at: string | null
  readonly paid_at: string | null
  readonly created_at: string
}

/** GET /v1/mch/trades（mch.trade.read）。 */
export function fetchMerchantOrders(query: QueryParams): Promise<PageResult<MerchantOrderView>> {
  return http.getPage<MerchantOrderView>('/v1/mch/trades', query)
}

/** GET /v1/mch/trades/detail（mch.trade.detail）。 */
export function fetchMerchantOrderDetail(payNo: string): Promise<MerchantOrderView> {
  return http.get<MerchantOrderView>('/v1/mch/trades/detail', { pay_no: payNo })
}
