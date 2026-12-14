import type { PageResult, QueryParams } from '@pos-web/request'
import { http } from './instance'

/** 平台交易单（运行时 snake_case；OpenAPI schema 为 camelCase）。 */
export interface AdminOrderView {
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
  /** §9.3：渠道未知态（PAYING + channel_status=UNKNOWN）单独可筛。 */
  readonly channel_status: string
  readonly status_display?: string
  readonly status_display_group?: string
  readonly attempt_no?: number
  readonly attempt_count?: number
  readonly expire_at: string | null
  readonly paid_at: string | null
  readonly created_at: string
}

/** §9.9.3 交易记录筛选：时间/主体/渠道/号源/场景/状态/金额/单号族/付款人/特征。 */
export interface AdminOrderFilters {
  readonly tenant_id?: string
  readonly sp_no?: string
  readonly mch_no?: string
  readonly app_id?: string
  /** 渠道多选，逗号分隔（如 WXPAY,ALIPAY）。 */
  readonly channel_codes?: string
  /** 号源精确（仅平台）。 */
  readonly source_no?: string
  readonly scene?: string
  /** 统一状态多选，逗号分隔；含 UNKNOWN 表示未知态。 */
  readonly statuses?: string
  readonly channel_status?: string
  readonly amount_min?: number
  readonly amount_max?: number
  readonly no?: string
  readonly pay_no?: string
  readonly out_trade_no?: string
  readonly channel_order_no?: string
  readonly refund_no?: string
  readonly no_suffix?: string
  readonly payer_tail?: string
  readonly has_refund?: boolean
  readonly has_split?: boolean
  readonly has_dispute?: boolean
  readonly abnormal_pool?: boolean
  readonly retry_over?: number
  readonly time_field?: 'TRADE' | 'COMPLETE'
  readonly from?: string
  readonly to?: string
  readonly order_by?: 'TRADE_TIME' | 'AMOUNT' | 'STATUS'
  readonly asc?: boolean
  readonly page?: number
  readonly page_size?: number
}

export interface CloseOrderPayload {
  readonly tenant_id: string
  readonly pay_no: string
}

/**
 * GET /v1/admin/trade/records（trade.order.page）。
 *
 * 后端返回 SearchResult（list/total/has_more/next_cursor/cursor_mode），
 * 这里适配成列表组件使用的 PageResult；total > 10000 时后端自动游标分页。
 */
export async function fetchAdminOrders(
  query: QueryParams
): Promise<PageResult<AdminOrderView>> {
  const data = await http.get<{
    list?: AdminOrderView[]
    total?: number
    has_more?: boolean
    next_cursor?: string | null
    cursor_mode?: boolean
  }>('/v1/admin/trade/records', query)
  return {
    list: data.list ?? [],
    total: data.total ?? 0,
    has_more: data.has_more === true
  }
}

/** GET /v1/admin/trade/orders/detail（trade.order.detail）。 */
export function fetchAdminOrderDetail(tenantId: string, payNo: string): Promise<AdminOrderView> {
  return http.get<AdminOrderView>('/v1/admin/trade/orders/detail', {
    tenant_id: tenantId,
    pay_no: payNo
  })
}

/** §9.9.5 交易详情一屏：状态时间线/回调/异常池/归属快照。 */
export interface AdminOrderDetailView {
  readonly order: AdminOrderView
  readonly traces: readonly {
    readonly from_status: string | null
    readonly to_status: string
    readonly source: string
    readonly reason_code: string | null
    readonly channel_status: string | null
    readonly operator: string | null
    readonly occurred_at: string
  }[]
  readonly callbacks: readonly {
    readonly callback_no: string
    readonly verify_result: string
    readonly process_result: string
    readonly fail_reason: string | null
    readonly received_at: string
  }[]
  readonly abnormals: readonly {
    readonly abnormal_no: string | null
    readonly pool_type: string
    readonly status: string
    readonly resolution: string | null
    readonly reason_code: string | null
    readonly deadline_at: string
  }[]
  readonly attribution: {
    readonly biz_owner: string
    readonly route_owner: string
    readonly cost_version: string
    readonly rate_version: string
    readonly snapshot_at: string
  } | null
}

export function fetchAdminOrderRecordsDetail(
  tenantId: string,
  payNo: string
): Promise<AdminOrderDetailView> {
  return http.get<AdminOrderDetailView>('/v1/admin/trade/records/detail', {
    tenant_id: tenantId,
    pay_no: payNo
  })
}

/** §9.9.8 平台退款记录（trade.refund.read）。 */
export interface AdminRefundView {
  readonly refund_no: string
  readonly out_refund_no: string
  readonly pay_no: string
  readonly amount: number
  readonly refundable_before: number
  readonly refundable_after: number | null
  readonly status: string
  readonly status_display?: string
  readonly channel_refund_no: string | null
}

export function fetchAdminRefunds(query: QueryParams): Promise<PageResult<AdminRefundView>> {
  return http.getPage<AdminRefundView>('/v1/admin/refunds', query)
}

export function fetchAdminRefundDetail(
  tenantId: string,
  refundNo: string
): Promise<AdminRefundView> {
  return http.get<AdminRefundView>('/v1/admin/refunds/detail', {
    tenant_id: tenantId,
    refund_no: refundNo
  })
}

/** §9.4 失败退款重试（渠道决定新单号/原单号；微信/支付宝沿用原单号）。 */
export function retryAdminRefund(
  tenantId: string,
  refundNo: string,
  idempotencyKey: string
): Promise<AdminRefundView> {
  return http.post<AdminRefundView>(
    '/v1/admin/refunds/retry',
    { tenant_id: tenantId, refund_no: refundNo },
    { idempotencyKey }
  )
}

/** POST /v1/admin/trade/orders/close（trade.order.close）。 */
export function closeAdminOrder(
  payload: CloseOrderPayload,
  idempotencyKey: string
): Promise<AdminOrderView> {
  return http.post<AdminOrderView>('/v1/admin/trade/orders/close', payload, {
    idempotencyKey
  })
}

/** 异常单（AbnormalOrderVO，运行时 snake_case）。 */
export interface AbnormalOrderView {
  readonly id: number
  readonly pay_no: string
  readonly tenant_id: string
  readonly pool_type: string
  readonly first_seen_at: string | null
  readonly deadline_at: string | null
  readonly query_count: number
  readonly last_query_at: string | null
  readonly status: string
  readonly handler: string | null
  readonly resolution: string | null
  readonly reason_code: string | null
  readonly closed_at: string | null
}

/** 异常单关闭请求体（CloseAbnormalRequest，运行时 snake_case）。 */
export interface CloseAbnormalPayload {
  readonly tenant_id: string
  readonly pay_no: string
  readonly pool_type: string
  readonly resolution: string
  readonly reason_code?: string
}

/** GET /v1/admin/trade/abnormals（trade.abnormal.read）；分页。 */
export function fetchAbnormalOrders(query: QueryParams): Promise<PageResult<AbnormalOrderView>> {
  return http.getPage<AbnormalOrderView>('/v1/admin/trade/abnormals', query)
}

/**
 * POST /v1/admin/trade/abnormal/close（trade.abnormal.write）。
 * 后端仅允许 RESOLVED → CLOSED，页面需先按状态裁剪入口。
 */
export function closeAbnormalOrder(
  payload: CloseAbnormalPayload,
  idempotencyKey: string
): Promise<AbnormalOrderView> {
  return http.post<AbnormalOrderView>('/v1/admin/trade/abnormal/close', payload, {
    idempotencyKey
  })
}
