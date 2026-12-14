import type { PageResult, QueryParams } from '@pos-web/request'
import { http } from './instance'

export interface MchHome {
  readonly period: string
  readonly today_amount_fen: number
  readonly today_count: number
  readonly abnormal_pending: number
  readonly pending_settle_fen: number
}

export interface ReconBatch {
  readonly batch_no: string
  readonly period: string
  readonly diff_count: number
  readonly status: string
}

export interface MchInvoice {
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

export interface MchStore {
  readonly id: number
  readonly store_no: string
  readonly store_name: string
  readonly address: string
  readonly business_hours: string
  readonly app_id: string
  readonly status: string
}

export interface MchTerminal {
  readonly id: number
  readonly terminal_no: string
  readonly store_no: string
  readonly device_type: string
  readonly bind_status: string
  readonly status: string
  readonly bound_at: string | null
  readonly last_online_at: string | null
}

export function fetchMchHome(): Promise<MchHome> {
  return http.get<MchHome>('/v1/mch/home')
}

export function fetchMchReconBatches(): Promise<ReconBatch[]> {
  return http.get<ReconBatch[]>('/v1/mch/recon/batches')
}

export function fetchMchReconDetail(batchNo: string): Promise<ReconBatch> {
  return http.get<ReconBatch>('/v1/mch/recon/batches/detail', { batch_no: batchNo })
}

/** GET /v1/mch/recon/batches/download?batch_no=（mch.recon.download）；返回 CSV 原文。 */
export function downloadMchReconCsv(batchNo: string): Promise<Blob> {
  return http.download('/v1/mch/recon/batches/download', { batch_no: batchNo })
}

/** 公告（P-MC 端侧）：GET /v1/mch/announcements（mch.announcement.read）。 */
export interface MchAnnouncement {
  readonly ann_no: string
  readonly scope: string
  readonly tenant_id: string | null
  readonly title: string
  readonly content_ref: string | null
  readonly publish_at: string | null
  readonly expire_at: string | null
  readonly status: string
}

export function fetchMchAnnouncements(): Promise<MchAnnouncement[]> {
  return http.get<MchAnnouncement[]>('/v1/mch/announcements')
}

export function fetchMchInvoices(): Promise<MchInvoice[]> {
  return http.get<MchInvoice[]>('/v1/mch/invoices')
}

export function fetchMchInvoiceDetail(invoiceNo: string): Promise<MchInvoice> {
  return http.get<MchInvoice>('/v1/mch/invoices/detail', { invoice_no: invoiceNo })
}

export function applyMchInvoice(
  payload: {
    scope: string
    period: string
    amount: number
    tax_rate_bp: number
    buyer_name: string
    request_no: string
  },
  idempotencyKey: string
): Promise<MchInvoice> {
  return http.post<MchInvoice>('/v1/mch/invoices', payload, { idempotencyKey })
}

export function fetchMchStores(): Promise<MchStore[]> {
  return http.get<MchStore[]>('/v1/mch/stores')
}

export function saveMchStore(
  payload: Record<string, unknown>,
  idempotencyKey: string
): Promise<unknown> {
  return http.post<unknown>('/v1/mch/stores', payload, { idempotencyKey })
}

export function changeMchStoreStatus(
  payload: { id: number; status: string },
  idempotencyKey: string
): Promise<unknown> {
  return http.post<unknown>('/v1/mch/stores/status', payload, { idempotencyKey })
}

export function fetchMchTerminals(): Promise<MchTerminal[]> {
  return http.get<MchTerminal[]>('/v1/mch/terminals')
}

export function saveMchTerminal(
  payload: Record<string, unknown>,
  idempotencyKey: string
): Promise<unknown> {
  return http.post<unknown>('/v1/mch/terminals', payload, { idempotencyKey })
}

export function unbindMchTerminal(id: number, idempotencyKey: string): Promise<unknown> {
  return http.post<unknown>('/v1/mch/terminals/unbind', { id }, { idempotencyKey })
}

/** MCH 应用列表返回 Map，键为 camelCase。 */
export interface MchAppRow {
  readonly id: number
  readonly appId: string
  readonly mchNo: string
  readonly appName: string
  readonly status: string
  readonly signType: string
  readonly notifyUrl: string
  readonly secretTail: string | null
}

export interface MchStaffRow {
  readonly userNo: string
  readonly tenantId: string
  readonly ownerType: string
  readonly loginName: string
  readonly status: string
  readonly createdAt: string
  readonly roles: string
}

export interface MchTicket {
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

export interface MchProfile {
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

export function fetchMchApps(): Promise<MchAppRow[]> {
  return http.get<MchAppRow[]>('/v1/mch/apps')
}

/** 开放 API 免签探活（01/02 §11）：只证明网络可达，不带应用信息。 */
export interface HelperPing {
  readonly status: string
}

export function pingHelper(): Promise<HelperPing> {
  return http.get<HelperPing>('/v1/helper/ping')
}

export function saveMchApp(
  payload: Record<string, unknown>,
  idempotencyKey: string
): Promise<unknown> {
  return http.post<unknown>('/v1/mch/apps', payload, { idempotencyKey })
}

export function rotateMchApp(appId: string, idempotencyKey: string): Promise<MchAppRow> {
  return http.post<MchAppRow>('/v1/mch/apps/rotate', { app_id: appId }, { idempotencyKey })
}

export function changeMchAppStatus(
  payload: { app_id: string; status: string },
  idempotencyKey: string
): Promise<unknown> {
  return http.post<unknown>('/v1/mch/apps/status', payload, { idempotencyKey })
}

export function fetchMchStaff(query: QueryParams): Promise<PageResult<MchStaffRow>> {
  return http.getPage<MchStaffRow>('/v1/mch/staff', query)
}

export function createMchStaff(
  payload: { login_name: string; role_code: string },
  idempotencyKey: string
): Promise<MchStaffRow> {
  return http.post<MchStaffRow>('/v1/mch/staff', payload, { idempotencyKey })
}

export function changeMchStaffRole(
  payload: { user_no: string; role_code: string },
  idempotencyKey: string
): Promise<MchStaffRow> {
  return http.post<MchStaffRow>('/v1/mch/staff/role', payload, { idempotencyKey })
}

export function changeMchStaffStatus(
  payload: { user_no: string; status: string },
  idempotencyKey: string
): Promise<MchStaffRow> {
  return http.post<MchStaffRow>('/v1/mch/staff/status', payload, { idempotencyKey })
}

export function fetchMchTickets(status?: string): Promise<MchTicket[]> {
  return http.get<MchTicket[]>('/v1/mch/tickets', { status: status || undefined })
}

export function fetchMchTicketDetail(ticketNo: string): Promise<MchTicket> {
  return http.get<MchTicket>('/v1/mch/tickets/detail', { ticket_no: ticketNo })
}

export function createMchTicket(
  payload: { ticket_type: string; priority: string; subject: string },
  idempotencyKey: string
): Promise<MchTicket> {
  return http.post<MchTicket>('/v1/mch/tickets', payload, { idempotencyKey })
}

export function replyMchTicket(
  payload: { ticket_no: string; content: string },
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/mch/tickets/reply', payload, { idempotencyKey })
}

export function fetchMchProfile(): Promise<MchProfile> {
  return http.get<MchProfile>('/v1/mch/profile')
}

/** 通用字段（§6.11.1）：主体信息不在此处，改名/类目必须走变更单。 */
export interface MchGeneralProfile {
  readonly mch_no: string
  readonly tenant_id: string
  readonly contact_name: string | null
  readonly contact_phone: string | null
  readonly address: string | null
  readonly business_hours: string | null
  readonly remark: string | null
}

export function fetchMchGeneralProfile(): Promise<MchGeneralProfile> {
  return http.get<MchGeneralProfile>('/v1/mch/profile/general')
}

export function updateMchProfile(
  payload: {
    mch_name?: string
    category_code?: string
    contact_name?: string
    contact_phone?: string
    address?: string
    business_hours?: string
    remark?: string
  },
  idempotencyKey: string
): Promise<MchProfile> {
  return http.post<MchProfile>('/v1/mch/profile', payload, { idempotencyKey })
}

export function saveMchChange(
  payload: {
    mchNo: string
    changeType: string
    materialDocRef: string
    rateVersionNo: string
    status: string
  },
  idempotencyKey: string
): Promise<unknown> {
  return http.post<unknown>('/v1/mch/entity/mch_change', payload, { idempotencyKey })
}
