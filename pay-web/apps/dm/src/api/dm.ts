import type { PageResult, QueryParams } from '@pos-web/request'
import { http } from './instance'

export interface DmHome {
  readonly period: string
  readonly today_amount_fen: number
  readonly today_count: number
  readonly abnormal_pending: number
  readonly pending_settle_fen: number
}

export interface DmTrade {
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

export interface DmSettlement {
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

export interface DmApp {
  readonly app_id: string
  readonly app_name: string
  readonly notify_url: string
  readonly ip_whitelist: string
  readonly scene_codes: string
  readonly status: string
  readonly sign_type: string
  readonly mch_no: string
}

export interface DmSecret {
  readonly app_id: string
  readonly secret_tail: string
}

export interface DmProfile {
  readonly mch_no: string
  readonly tenant_id: string
  readonly mch_name: string
  readonly sp_no: string
  readonly entry_mode: string
  readonly category_code: string
  readonly status: string
  readonly risk_level: string
  readonly apply_no: string | null
  readonly apply_step: string | null
  readonly apply_status: string | null
}

export interface DmRefund {
  readonly refund_no: string
  readonly out_refund_no: string
  readonly pay_no: string
  readonly amount: number
  readonly refundable_before: number
  readonly refundable_after: number | null
  readonly status: string
}

export function fetchDmHome(): Promise<DmHome> {
  return http.get<DmHome>('/v1/dm/home')
}

export function fetchDmTrades(query: QueryParams): Promise<PageResult<DmTrade>> {
  return http.getPage<DmTrade>('/v1/dm/trades', query)
}

export function fetchDmTradeDetail(payNo: string): Promise<DmTrade> {
  return http.get<DmTrade>('/v1/dm/trades/detail', { pay_no: payNo })
}

export function applyDmRefund(
  payload: { pay_no: string; out_refund_no: string; amount: number; reason_code?: string },
  idempotencyKey: string
): Promise<DmRefund> {
  return http.post<DmRefund>('/v1/dm/refunds', payload, { idempotencyKey })
}

export function fetchDmSettlements(): Promise<DmSettlement[]> {
  return http.get<DmSettlement[]>('/v1/dm/settlements')
}

export function fetchDmSettlementDetail(settleNo: string): Promise<DmSettlement> {
  return http.get<DmSettlement>('/v1/dm/settlements/detail', { settle_no: settleNo })
}

export function fetchDmApps(): Promise<DmApp[]> {
  return http.get<DmApp[]>('/v1/dm/apps')
}

export function createDmApp(
  payload: {
    app_id: string
    app_name: string
    notify_url: string
    scene_codes: string
    ip_whitelist: string
  },
  idempotencyKey: string
): Promise<DmSecret> {
  return http.post<DmSecret>('/v1/dm/apps', payload, { idempotencyKey })
}

export function rotateDmApp(appId: string, idempotencyKey: string): Promise<DmSecret> {
  return http.post<DmSecret>(`/v1/dm/apps/rotate?app_id=${encodeURIComponent(appId)}`, undefined, {
    idempotencyKey
  })
}

export function fetchDmProfile(): Promise<DmProfile> {
  return http.get<DmProfile>('/v1/dm/profile')
}

export function updateDmProfile(
  payload: { mch_name: string; category_code: string },
  idempotencyKey: string
): Promise<DmProfile> {
  return http.post<DmProfile>('/v1/dm/profile', payload, { idempotencyKey })
}

export function submitDmProfile(
  idempotencyKey: string
): Promise<{ change_no: string; status: string }> {
  return http.post<{ change_no: string; status: string }>('/v1/dm/profile/submit', undefined, {
    idempotencyKey
  })
}

// ------------------------------------------------------------------ 直连专属（需求 §7）

/** 渠道签约关系：直连持自有商户号，不经服务商与号源。 */
export interface DmChannelSign {
  readonly channel_code: string
  readonly channel_name: string
  readonly own_merchant_no: string | null
  readonly protocol_version: string
  readonly sign_status: string
  readonly signed_at: string | null
  readonly expire_at: string | null
  readonly app_id: string | null
}

/** GET /v1/dm/channel-sign（dm.profile.read）。 */
export function fetchDmChannelSigns(): Promise<{
  mch_no: string
  signs: DmChannelSign[]
}> {
  return http.get<{ mch_no: string; signs: DmChannelSign[] }>('/v1/dm/channel-sign')
}

/** 门店与独立结算配置。 */
export interface DmSettleStore {
  readonly store_no: string
  readonly store_name: string
  readonly settle_mode: string
  readonly independent: boolean
  readonly account_mask: string
}

export interface DmSettleConfig {
  readonly mch_no: string
  readonly settle_mode: string
  readonly settle_account_name: string
  readonly settle_account_mask: string
  readonly bank_name: string
  readonly verified: boolean
  readonly verified_at: string | null
  readonly stores: readonly DmSettleStore[]
}

/** GET /v1/dm/settle-config（dm.settlement.read）。 */
export function fetchDmSettleConfig(): Promise<DmSettleConfig> {
  return http.get<DmSettleConfig>('/v1/dm/settle-config')
}

/** 合单四前置校验结果。 */
export interface DmCombinePrecondition {
  readonly key: string
  readonly label: string
  readonly passed: boolean
}

export interface DmCombineResult {
  readonly enabled: boolean
  readonly preconditions: readonly DmCombinePrecondition[]
}

/** POST /v1/dm/combine（dm.profile.update）。 */
export function setDmCombine(
  enabled: boolean,
  idempotencyKey: string
): Promise<DmCombineResult> {
  return http.post<DmCombineResult>('/v1/dm/combine', { enabled }, { idempotencyKey })
}

/** GET /v1/dm/combine（dm.profile.read）：当前开关 + 四项前置（不会像 POST false 那样误关闭）。 */
export function fetchDmCombine(): Promise<DmCombineResult> {
  return http.get<DmCombineResult>('/v1/dm/combine')
}

/** 直连对账批次。 */
export interface DmReconBatch {
  readonly batch_no: string
  readonly period: string
  readonly diff_count: number
  readonly status: string
  readonly matched_amount_fen: number
  readonly matched_amount_display: string
}

/** GET /v1/dm/recon（dm.settlement.read）。 */
export function fetchDmReconBatches(): Promise<DmReconBatch[]> {
  return http.get<DmReconBatch[]>('/v1/dm/recon')
}
