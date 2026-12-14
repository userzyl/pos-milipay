import type { PageResult, QueryParams } from '@pos-web/request'
import { http } from './instance'

/** 服务商首页聚合（运行时 snake_case）。 */
export interface PartnerHome {
  readonly period: string
  readonly merchant_count: number
  readonly trade_amount_fen: number
  readonly trade_count: number
  readonly abnormal_pending: number
  readonly profit_pending_fen: number
  readonly profit_pending_count: number
}

/** 服务商名下商户（MchView，运行时 snake_case）。 */
export interface PartnerMchView {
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

export interface PartnerApplyView {
  readonly apply_no: string
  readonly tenant_id: string
  readonly mch_no: string
  readonly sp_no: string
  readonly entry_mode: string
  readonly step: string
  readonly status: string
  readonly platform_explain: string | null
}

export interface PartnerMchChangeView {
  readonly change_no: string
  readonly tenant_id: string
  readonly mch_no: string
  readonly change_type: string
  readonly material_doc_ref: string
  readonly rate_version_no: string
  readonly status: string
  readonly operator: string
}

export interface PartnerSpView {
  readonly sp_no: string
  readonly tenant_id: string
  readonly sp_name: string
  readonly status: string
  readonly agent_level: number
  readonly parent_sp_no: string | null
  readonly guarantee_amount: number
  readonly contact_mobile_mask: string | null
}

export interface PartnerSourceView {
  readonly source_no: string
  readonly channel_code: string
  readonly source_name: string
  readonly owner_tenant_id: string
  readonly status: string
  readonly remain_quota: number | null
  readonly health_score: number | null
}

export interface PartnerRouteCandidate {
  readonly source_no: string
  readonly channel_code: string
}

export interface PartnerRouteDecision {
  readonly ok: boolean
  readonly selected_source_no: string | null
  readonly selected_channel_code: string | null
  readonly no_route_reason: string | null
  readonly candidates: readonly PartnerRouteCandidate[]
  readonly eliminated: readonly unknown[]
  readonly elapsed_ms: number
}

export interface PartnerProfileSubmit {
  readonly sp_no: string
  readonly tenant_id: string
  readonly submit_status: string
  readonly submitted_at: string
}

export interface PartnerApplyPayload {
  readonly mch_no?: string
  readonly channel_code: string
  readonly scene_code: string
  readonly source_no: string
  readonly category_code: string
  readonly mch_name: string
  readonly contract_type: string
}

export interface PartnerChangePayload {
  readonly mch_no: string
  readonly change_type: string
  readonly material_doc_ref: string
  readonly rate_version_no: string
}

export function fetchPartnerHome(period?: string): Promise<PartnerHome> {
  return http.get<PartnerHome>('/v1/partner/home', { period: period || undefined })
}

export function fetchPartnerMerchants(query: QueryParams): Promise<PageResult<PartnerMchView>> {
  return http.getPage<PartnerMchView>('/v1/partner/merchants', query)
}

export function fetchPartnerMerchantDetail(mchNo: string): Promise<PartnerMchView> {
  return http.get<PartnerMchView>('/v1/partner/merchants/detail', { mch_no: mchNo })
}

export function applyPartnerMerchant(
  payload: PartnerApplyPayload,
  idempotencyKey: string
): Promise<PartnerApplyView> {
  return http.post<PartnerApplyView>('/v1/partner/merchants/apply', payload, {
    idempotencyKey
  })
}

export function reviewPartnerMerchant(
  payload: { apply_no: string; decision: 'APPROVE' | 'REJECT'; reason: string },
  idempotencyKey: string
): Promise<PartnerApplyView> {
  return http.post<PartnerApplyView>('/v1/partner/merchants/review', payload, {
    idempotencyKey
  })
}

export function changePartnerMerchant(
  payload: PartnerChangePayload,
  idempotencyKey: string
): Promise<PartnerMchChangeView> {
  return http.post<PartnerMchChangeView>('/v1/partner/merchants/change', payload, {
    idempotencyKey
  })
}

export function fetchPartnerSources(): Promise<PartnerSourceView[]> {
  return http.get<PartnerSourceView[]>('/v1/partner/sources')
}

export function fetchPartnerSourceDetail(sourceNo: string): Promise<PartnerSourceView> {
  return http.get<PartnerSourceView>('/v1/partner/sources/detail', { source_no: sourceNo })
}

/**
 * P-SP-13 服务商号源分配视图（自家）。
 *
 * 只返回本服务商名下号源与分配额度；不返回成本、凭证、路由规则（§4.3、§3.8）。
 * 金额单位为分。
 */
export interface PartnerSourceAllocation {
  readonly source_no: string
  readonly source_name: string
  readonly channel_code: string
  readonly status: string
  readonly allocated_fen: number
  readonly used_fen: number
  readonly allocated_merchant_count: number
  readonly remaining_fen: number
}

export function fetchPartnerSourceAllocation(): Promise<PartnerSourceAllocation[]> {
  return http.get<PartnerSourceAllocation[]>('/v1/partner/source-allocation')
}

export function partnerRouteView(payload: {
  mch_no: string
  channel_code: string
  scene: string
  category_code: string
  amount_fen: number
  request_key: string
}): Promise<PartnerRouteDecision> {
  return http.post<PartnerRouteDecision>('/v1/partner/route-view', payload)
}

export function fetchPartnerProfile(): Promise<PartnerSpView> {
  return http.get<PartnerSpView>('/v1/partner/profile')
}

export function updatePartnerProfile(
  payload: { sp_name: string; legal_person?: string; contact_mobile_mask: string },
  idempotencyKey: string
): Promise<PartnerSpView> {
  return http.post<PartnerSpView>('/v1/partner/profile', payload, { idempotencyKey })
}

export function submitPartnerProfile(idempotencyKey: string): Promise<PartnerProfileSubmit> {
  return http.post<PartnerProfileSubmit>('/v1/partner/profile/submit', undefined, {
    idempotencyKey
  })
}

/** 代理关系（运行时 snake_case）。 */
export interface PartnerAgent {
  readonly relation_no: string
  readonly sp_no: string
  readonly parent_no: string
  readonly child_no: string
  readonly level: number
  readonly status: string
  readonly invite_code: string | null
  readonly bound_mch_count: number | null
}

/** 推广员（运行时 snake_case）。 */
export interface PartnerPromoter {
  readonly promoter_no: string
  readonly sp_no: string
  readonly name: string
  readonly invite_code: string
  readonly status: string
  readonly joined_at: string
  readonly bound_mch_count: number
}

/** 推广员-商户归属关系。 */
export interface PartnerPromoterRelation {
  readonly relation_no: string
  readonly promoter_no: string
  readonly mch_no: string
  readonly bound_at: string
  readonly status: string
}

/** 分润单（沿用 ProfitOrder 字段）。 */
export interface PartnerProfit {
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

/** 结算单（沿用 SettleOrder 字段）。 */
export interface PartnerSettlement {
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

/** 发票（运行时 snake_case）。 */
export interface PartnerInvoice {
  readonly invoice_no: string
  readonly invoice_type: string
  readonly origin_invoice_no: string | null
  readonly scope: string
  readonly period: string
  readonly request_no: string
  readonly amount: number
  readonly tax_rate_bp: number
  readonly tax_amount: number
  readonly buyer_name: string
  readonly status: string
  readonly requested_at: string
  readonly issued_at: string | null
  readonly delivered_at: string | null
  readonly file_ref: string | null
}

/** 工单（运行时 snake_case）。 */
export interface PartnerTicket {
  readonly ticket_no: string
  readonly ticket_type: string
  readonly priority: string
  readonly source: string
  readonly subject: string
  readonly status: string
  readonly assignee: string | null
  readonly first_resp_at: string | null
  readonly resolved_at: string | null
  readonly sla_ok: number | null
  readonly first_resp_deadline: string | null
}

export function fetchPartnerAgents(query: QueryParams): Promise<PageResult<PartnerAgent>> {
  return http.getPage<PartnerAgent>('/v1/partner/agents', query)
}

export function createPartnerAgent(
  payload: { parent_no: string; child_no: string; level: number; path: string },
  idempotencyKey: string
): Promise<PartnerAgent> {
  return http.post<PartnerAgent>('/v1/partner/agents', payload, { idempotencyKey })
}

export function changePartnerAgentStatus(
  payload: { relation_no: string; status: string },
  idempotencyKey: string
): Promise<PartnerAgent> {
  return http.post<PartnerAgent>('/v1/partner/agents/status', payload, { idempotencyKey })
}

export function fetchPartnerPromoters(query: QueryParams): Promise<PageResult<PartnerPromoter>> {
  return http.getPage<PartnerPromoter>('/v1/partner/promoters', query)
}

export function createPartnerPromoter(
  name: string,
  idempotencyKey: string
): Promise<PartnerPromoter> {
  return http.post<PartnerPromoter>('/v1/partner/promoters', { name }, { idempotencyKey })
}

export function changePartnerPromoterStatus(
  payload: { promoter_no: string; status: string },
  idempotencyKey: string
): Promise<PartnerPromoter> {
  return http.post<PartnerPromoter>('/v1/partner/promoters/status', payload, { idempotencyKey })
}

export function fetchPartnerPromoterRelations(
  query: QueryParams
): Promise<PageResult<PartnerPromoterRelation>> {
  return http.getPage<PartnerPromoterRelation>('/v1/partner/promoters/relations', query)
}

export function fetchPartnerProfits(): Promise<PartnerProfit[]> {
  return http.get<PartnerProfit[]>('/v1/partner/profits')
}

export function fetchPartnerProfitDetail(profitNo: string): Promise<PartnerProfit> {
  return http.get<PartnerProfit>('/v1/partner/profits/detail', { profit_no: profitNo })
}

export function fetchPartnerSettlements(): Promise<PartnerSettlement[]> {
  return http.get<PartnerSettlement[]>('/v1/partner/settlements')
}

export function fetchPartnerSettlementDetail(settleNo: string): Promise<PartnerSettlement> {
  return http.get<PartnerSettlement>('/v1/partner/settlements/detail', { settle_no: settleNo })
}

export function fetchPartnerInvoices(): Promise<PartnerInvoice[]> {
  return http.get<PartnerInvoice[]>('/v1/partner/invoices')
}

export function fetchPartnerInvoiceDetail(invoiceNo: string): Promise<PartnerInvoice> {
  return http.get<PartnerInvoice>('/v1/partner/invoices/detail', { invoice_no: invoiceNo })
}

export function applyPartnerInvoice(
  payload: {
    scope: string
    period: string
    amount: number
    tax_rate_bp: number
    buyer_name: string
    request_no: string
  },
  idempotencyKey: string
): Promise<PartnerInvoice> {
  return http.post<PartnerInvoice>('/v1/partner/invoices', payload, { idempotencyKey })
}

export function fetchPartnerTickets(status?: string): Promise<PartnerTicket[]> {
  return http.get<PartnerTicket[]>('/v1/partner/tickets', { status: status || undefined })
}

export function fetchPartnerTicketDetail(ticketNo: string): Promise<PartnerTicket> {
  return http.get<PartnerTicket>('/v1/partner/tickets/detail', { ticket_no: ticketNo })
}

export function createPartnerTicket(
  payload: { ticket_type: string; priority: string; subject: string },
  idempotencyKey: string
): Promise<PartnerTicket> {
  return http.post<PartnerTicket>('/v1/partner/tickets', payload, { idempotencyKey })
}

export function replyPartnerTicket(
  payload: { ticket_no: string; content: string },
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/partner/tickets/reply', payload, { idempotencyKey })
}

/** 公告（P-SP 端侧）：GET /v1/partner/announcements（sp.announcement.read）。 */
export interface PartnerAnnouncement {
  readonly ann_no: string
  readonly scope: string
  readonly tenant_id: string | null
  readonly title: string
  readonly content_ref: string | null
  readonly publish_at: string | null
  readonly expire_at: string | null
  readonly status: string
}

export function fetchPartnerAnnouncements(): Promise<PartnerAnnouncement[]> {
  return http.get<PartnerAnnouncement[]>('/v1/partner/announcements')
}
