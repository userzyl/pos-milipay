import type { PageResult, QueryParams } from '@pos-web/request'
import { http } from './instance'

/** 账号/角色接口返回未类型化 Map；页面按实际键读取。 */
export type GovernMap = Record<string, unknown>

/** 审批单（运行时 snake_case）。 */
export interface ApprovalOrder {
  readonly approval_no: string
  readonly biz_type: string
  readonly ref_no: string
  readonly tenant_id: string
  readonly amount: number | null
  readonly status: string
  readonly submitter: string
  readonly current_node: number
  readonly submitted_at: string | null
  readonly finished_at: string | null
}

export interface ApprovalDecisionPayload {
  readonly approval_no: string
  readonly decision: 'APPROVE' | 'REJECT'
  readonly comment: string
}

/** 续约订阅视图（后端 Map，键为 snake_case）。 */
export interface RenewalRow {
  readonly tenant_id: string
  readonly sub_no: string
  readonly plan_no: string
  readonly start_at: string | null
  readonly end_at: string | null
  readonly days_left: number
  readonly renewal_stage: string
  readonly risk_flag: string | null
  readonly result: string | null
}

export function fetchAccounts(query: QueryParams): Promise<PageResult<GovernMap>> {
  return http.getPage<GovernMap>('/v1/admin/govern/accounts', query)
}

export function fetchRoles(tenantId?: string): Promise<GovernMap[]> {
  return http.get<GovernMap[]>('/v1/admin/govern/roles', {
    tenant_id: tenantId || undefined
  })
}

export function fetchApprovals(status?: string): Promise<ApprovalOrder[]> {
  return http.get<ApprovalOrder[]>('/v1/admin/govern/approvals', {
    status: status || undefined
  })
}

export function decideApproval(
  payload: ApprovalDecisionPayload,
  idempotencyKey: string
): Promise<ApprovalOrder> {
  return http.post<ApprovalOrder>('/v1/admin/govern/approvals/decide', payload, {
    idempotencyKey
  })
}

export function fetchRenewals(query: QueryParams): Promise<PageResult<RenewalRow>> {
  return http.getPage<RenewalRow>('/v1/admin/govern/saas/renewals', query)
}

export function fetchRenewalDetail(tenantId: string, subNo: string): Promise<RenewalRow> {
  return http.get<RenewalRow>('/v1/admin/govern/saas/renewals/detail', {
    tenant_id: tenantId,
    sub_no: subNo
  })
}

/* ------------------------------------------------------------------ *
 * 配置 / 公告 / 告警 / 工单 / 任务 / 通知（08 §3 ⑪、F13 §治理）
 * 配置只读：openapi 里 /v1/admin/govern/configs 只有 GET，改配置走发布单。
 * ------------------------------------------------------------------ */

export interface ConfigItem {
  readonly config_no: string
  readonly scope_type: string | null
  readonly scope_ref: string | null
  readonly config_key: string
  readonly config_value: string | null
  readonly hot_reload: number | null
  readonly version: number | null
  readonly status: string
}

export function fetchConfigs(query: QueryParams): Promise<ConfigItem[]> {
  return http.get<ConfigItem[]>('/v1/admin/govern/configs', query)
}

export interface Announcement {
  readonly ann_no: string
  readonly scope: string
  readonly tenant_id: string | null
  readonly title: string
  readonly content_ref: string | null
  readonly publish_at: string | null
  readonly expire_at: string | null
  readonly status: string
}

export function fetchAnnouncements(query: QueryParams): Promise<PageResult<Announcement>> {
  return http.getPage<Announcement>('/v1/admin/govern/announcements', query)
}

export interface AnnouncementDraft {
  readonly ann_no: string
  readonly scope: string
  readonly tenant_id?: string
  readonly title: string
  readonly content_ref?: string
  readonly publish_at?: string
  readonly expire_at?: string
}

export function saveAnnouncement(
  draft: AnnouncementDraft,
  idempotencyKey: string
): Promise<Announcement> {
  return http.post<Announcement>('/v1/admin/govern/announcements', draft, { idempotencyKey })
}

export function publishAnnouncement(annNo: string, publishAt: string): Promise<void> {
  return http.post<void>('/v1/admin/govern/announcements/publish', {
    ann_no: annNo,
    publish_at: publishAt
  })
}

export function offlineAnnouncement(annNo: string): Promise<void> {
  return http.post<void>('/v1/admin/govern/announcements/offline', { ann_no: annNo })
}

/** 告警（AlertRecordPO）；确认动作的请求体是 camelCase（alertNo/handler）。 */
export interface AlertRecord {
  readonly alert_no: string
  readonly level: string
  readonly rule_code: string | null
  readonly object_ref: string | null
  readonly fired_at: string | null
  readonly acked_at: string | null
  readonly resolved_at: string | null
  readonly handler: string | null
  readonly notify_channels: string | null
}

export function fetchAlerts(query: QueryParams): Promise<AlertRecord[]> {
  return http.get<AlertRecord[]>('/v1/admin/govern/alerts', query)
}

export function ackAlert(alertNo: string, handler: string): Promise<void> {
  return http.post<void>('/v1/admin/govern/alerts/ack', { alertNo, handler })
}

export interface TicketRow {
  readonly ticket_no: string
  readonly ticket_type: string
  readonly tenant_id: string | null
  readonly priority: string
  readonly source: string | null
  readonly subject: string
  readonly status: string
  readonly assignee: string | null
  readonly first_resp_at: string | null
  readonly resolved_at: string | null
  readonly sla_ok: number | null
  readonly first_resp_deadline: string | null
}

export function fetchTickets(query: QueryParams): Promise<TicketRow[]> {
  return http.get<TicketRow[]>('/v1/admin/govern/tickets', query)
}

/* ------------------------------------------------------------------ *
 * §15.2 代操作：申请 → 双人复核 → 进入/退出审计
 * ------------------------------------------------------------------ */

export interface ActAsRequestRow {
  readonly request_no: string
  readonly applicant_id: string
  readonly target_tenant_id: string
  readonly reason: string
  readonly status: string
  readonly approver1_id: string | null
  readonly approver2_id: string | null
  readonly approval_no: string | null
  readonly requested_start_at: string | null
  readonly requested_expire_at: string | null
  readonly created_at: string | null
}

export interface ActAsApplyPayload {
  readonly target_tenant_id: string
  readonly reason: string
  readonly scope_json: string
  readonly start_at: string
  readonly expire_at: string
}

export function fetchActAsRequests(query: QueryParams): Promise<PageResult<ActAsRequestRow>> {
  return http.getPage<ActAsRequestRow>('/v1/admin/act-as', query)
}

export function applyActAs(
  payload: ActAsApplyPayload,
  idempotencyKey: string
): Promise<ActAsRequestRow> {
  return http.post<ActAsRequestRow>('/v1/admin/act-as/apply', payload, { idempotencyKey })
}

export function decideActAs(
  requestNo: string,
  decision: 'APPROVE' | 'REJECT',
  idempotencyKey: string
): Promise<ActAsRequestRow> {
  return http.post<ActAsRequestRow>('/v1/admin/act-as/decide', {
    request_no: requestNo,
    decision
  }, { idempotencyKey })
}

/** 任务定义（Definition）：financial 标记决定是否必须走复核。 */
export interface JobDefinition {
  readonly code: string
  readonly category: string | null
  readonly financial: boolean | null
  readonly dimension: string | null
  readonly cron: string | null
}

export function fetchJobDefinitions(): Promise<JobDefinition[]> {
  return http.get<JobDefinition[]>('/v1/admin/job/definitions')
}

export function executeJob(jobCode: string, shardNo: number): Promise<void> {
  return http.post<void>('/v1/admin/job/execute', { jobCode, shardNo })
}

export function startJob(jobCode: string, shardNo: number): Promise<void> {
  return http.post<void>('/v1/admin/job/start', { jobCode, shardNo })
}

export function rerunJob(jobNo: string, approver: string, reason: string): Promise<void> {
  return http.post<void>('/v1/admin/job/rerun', { jobNo, approver, reason })
}

export function finishJob(
  jobNo: string,
  status: string,
  total: number,
  fail: number,
  costMs: number
): Promise<void> {
  return http.post<void>('/v1/admin/job/finish', { jobNo, status, total, fail, costMs })
}

/** 通知外发（OutboxMessagePO）：重发同一 messageNo，不新建消息。 */
export interface NotifyMessage {
  readonly message_no: string
  readonly tenant_id: string | null
  readonly aggregate_type: string | null
  readonly aggregate_id: string | null
  readonly event_type: string | null
  readonly status: string
  readonly retry_count: number | null
  readonly next_retry_at: string | null
  readonly published_at: string | null
  readonly last_error: string | null
}

export function fetchNotifyMessages(query: QueryParams): Promise<NotifyMessage[]> {
  return http.get<NotifyMessage[]>('/v1/admin/notify/messages', query)
}

export function resendNotifyMessage(messageNo: string): Promise<void> {
  return http.post<void>('/v1/admin/notify/resend', { messageNo })
}

export function checkNotifyEndpoint(): Promise<void> {
  return http.post<void>('/v1/admin/notify/endpoint/status', {})
}
