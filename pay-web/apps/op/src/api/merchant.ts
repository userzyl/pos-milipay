import type { PageResult, QueryParams } from '@pos-web/request'
import { http } from './instance'

/** 商户视图（运行时 snake_case）。 */
export interface MchView {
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

/** 直连商户视图。 */
export interface DirectMchView {
  readonly tenant_id: string
  readonly mch_no: string
  readonly mch_name: string
  readonly status: string
  readonly settle_mode: string
  readonly channel_code: string
  readonly channel_mch_no?: string
  readonly agreement_version?: string
  readonly expire_at?: string | null
  readonly combine_pay_enabled: number
  readonly risk_level?: string
  readonly kyc_status?: string | null
  readonly todo_count?: number
}

/** 进件申请视图。 */
export interface ApplyView {
  readonly apply_no: string
  readonly tenant_id: string
  readonly mch_no: string
  readonly sp_no: string
  readonly entry_mode: string
  readonly step: string
  readonly status: string
  readonly platform_explain: string | null
}

export interface MerchantReviewPayload {
  readonly tenant_id: string
  readonly no: string
  readonly status: 'ACTIVE' | 'SUSPENDED'
}

export interface ApplyAdvancePayload {
  readonly apply_no: string
  readonly target_step: string
}

export interface ExportTaskView {
  readonly export_no: string
  readonly status: string
  readonly row_cnt: number | null
}

export function fetchAdminMerchants(query: QueryParams): Promise<MchView[]> {
  return http.get<MchView[]>('/v1/admin/mch/list', query)
}

/* ------------------------------------------------ §6.11.2 增强列表与详情聚合 */

export interface MerchantListRow {
  readonly mch_no: string
  readonly mch_name: string
  readonly tenant_id: string
  readonly sp_no: string
  readonly sp_name: string | null
  readonly entry_mode: string
  readonly category_code: string
  readonly status: string
  readonly risk_level: string
  readonly kyc_status: string | null
  readonly rate_version: string | null
  readonly rate_bp: number | null
  readonly channel_report_status: Readonly<Record<string, string>>
  readonly todo_count: number
  readonly qualification_expiring: boolean
  readonly created_at: string
}

export interface MerchantListPage {
  readonly list: readonly MerchantListRow[]
  readonly total: number
  readonly has_more: boolean
}

export interface MerchantQuery {
  readonly status?: string
  readonly keyword?: string
  readonly sp_no?: string
  readonly category_code?: string
  readonly risk_level?: string
  readonly kyc_status?: string
  readonly report_status?: string
  readonly created_from?: string
  readonly created_to?: string
  readonly qualification_expiring?: boolean
  readonly has_todo?: boolean
  readonly sort_by?: 'risk_level' | 'todo_count' | 'created_at'
  readonly ascending?: boolean
  readonly page?: number
  readonly page_size?: number
}

export function queryAdminMerchants(query: MerchantQuery): Promise<MerchantListPage> {
  return http.get<MerchantListPage>('/v1/admin/mch/query',
    query as unknown as Readonly<Record<string, string | number | boolean | null | undefined>>)
}

export interface MerchantOverview {
  readonly profile: Readonly<Record<string, unknown>>
  readonly kyc: Readonly<Record<string, unknown>> | null
  readonly applications: readonly Readonly<Record<string, unknown>>[]
  readonly rates: readonly Readonly<Record<string, unknown>>[]
  readonly apps: readonly Readonly<Record<string, unknown>>[]
  readonly stores: readonly Readonly<Record<string, unknown>>[]
  readonly terminals: readonly Readonly<Record<string, unknown>>[]
  readonly qrcodes: readonly Readonly<Record<string, unknown>>[]
  readonly restrictions: readonly Readonly<Record<string, unknown>>[]
  readonly qualifications: readonly Readonly<Record<string, unknown>>[]
  readonly recent_trades: readonly Readonly<Record<string, unknown>>[]
  readonly unavailable: readonly string[]
}

export function fetchAdminMerchantOverview(params: {
  readonly tenant_id?: string
  readonly mch_no: string
  readonly sp_no?: string
}): Promise<MerchantOverview> {
  return http.get<MerchantOverview>('/v1/admin/mch/overview', params)
}

export function fetchAdminMerchantDetail(tenantId: string, mchNo: string): Promise<MchView> {
  return http.get<MchView>('/v1/admin/mch/detail', { tenant_id: tenantId, mch_no: mchNo })
}

export function reviewAdminMerchant(
  payload: MerchantReviewPayload,
  idempotencyKey: string
): Promise<MchView> {
  return http.post<MchView>('/v1/admin/mch/review', payload, { idempotencyKey })
}

export function fetchAdminApplyments(query: QueryParams): Promise<ApplyView[]> {
  return http.get<ApplyView[]>('/v1/admin/mch/applyments', query)
}

export function advanceAdminApplyment(
  payload: ApplyAdvancePayload,
  idempotencyKey: string
): Promise<ApplyView> {
  return http.post<ApplyView>('/v1/admin/mch/apply/advance', payload, { idempotencyKey })
}

export function fetchAdminDirects(query: QueryParams): Promise<PageResult<DirectMchView>> {
  return http.getPage<DirectMchView>('/v1/admin/dm', query)
}

export function fetchAdminDirectDetail(tenantId: string, mchNo: string): Promise<DirectMchView> {
  return http.get<DirectMchView>('/v1/admin/dm/detail', {
    tenant_id: tenantId,
    mch_no: mchNo
  })
}

export function exportAdminDirects(
  status: string | undefined,
  idempotencyKey: string
): Promise<ExportTaskView> {
  const suffix = status ? `?status=${encodeURIComponent(status)}` : ''
  return http.post<ExportTaskView>(`/v1/admin/dm/export${suffix}`, undefined, {
    idempotencyKey
  })
}
