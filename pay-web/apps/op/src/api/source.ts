import type { QueryParams } from '@pos-web/request'
import { http } from './instance'

/** 号源视图（运行时 snake_case）。 */
export interface SourceView {
  readonly source_no: string
  readonly channel_code: string
  readonly source_name: string
  readonly owner_tenant_id: string
  readonly status: string
  readonly remain_quota: number | null
  readonly health_score: number | null
  /** §4.10.3 列表列（平台侧；服务商侧不返回成本/凭证） */
  readonly channel_name?: string | null
  readonly sp_no?: string | null
  readonly access_mode?: string | null
  readonly region_tag?: string | null
  readonly remain_quota_fen?: number | null
  readonly remain_quota_display?: string | null
  readonly single_limit_fen?: number | null
  readonly single_limit_display?: string | null
  readonly daily_limit_fen?: number | null
  readonly daily_limit_display?: string | null
  readonly success_rate_bp?: number | null
  readonly unknown_count?: number | null
  readonly abnormal_pending?: number | null
  readonly cert_expire_date?: string | null
  readonly cost_version?: string | null
}

export interface SourceStatusPayload {
  readonly source_no: string
  readonly status: string
  /** §4.10.2：状态流转原因，后端落 source_status_log。 */
  readonly reason?: string
}

export function fetchAdminSources(query: QueryParams): Promise<SourceView[]> {
  return http.get<SourceView[]>('/v1/admin/source/list', query)
}

export function fetchAdminSourceDetail(sourceNo: string): Promise<SourceView> {
  return http.get<SourceView>('/v1/admin/source/detail', { source_no: sourceNo })
}

export function changeAdminSourceStatus(
  payload: SourceStatusPayload,
  idempotencyKey: string
): Promise<SourceView> {
  return http.post<SourceView>('/v1/admin/source/status', payload, { idempotencyKey })
}

/* ------------------------------------------------------------------ *
 * 号源详情五页签（08 §2.1）：容量 / 场景 / AppID / 接入参数 / 健康
 * 读接口均按 source_no 过滤；写接口一律带幂等键。
 * ------------------------------------------------------------------ */

/** 容量与限额（SourceCapacityPO，运行时 snake_case）。 */
export interface SourceCapacityView {
  readonly source_no: string
  readonly single_limit: number | null
  readonly daily_limit: number | null
  readonly monthly_limit: number | null
  readonly tps_limit: number | null
  readonly warn_threshold: number | null
  readonly temp_limit: number | null
  readonly temp_expire_at: string | null
  readonly used_today: number | null
  readonly used_month: number | null
  /** §4.3：本次限额变更生效时间与审批留痕。 */
  readonly effective_from?: string | null
  readonly audit_by?: string | null
  readonly audit_no?: string | null
}

export function fetchSourceCapacity(sourceNo: string): Promise<SourceCapacityView> {
  return http.get<SourceCapacityView>('/v1/admin/source/capacity', { source_no: sourceNo })
}

export type SourceCapacityPayload = Omit<SourceCapacityView, 'used_today' | 'used_month'> & {
  readonly single_limit: number
  readonly daily_limit: number
  readonly monthly_limit: number
  readonly tps_limit: number
  readonly warn_threshold: number
  /** §4.3：true = 临时提额/立即生效；false/省略 = 次日 00:00 生效。 */
  readonly immediate?: boolean
  readonly approval_no?: string
}

export function saveSourceCapacity(
  payload: SourceCapacityPayload,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/source/capacity', payload, { idempotencyKey })
}

/** 临时提额（ReserveRequest）。 */
export interface SourceReservePayload {
  readonly source_no: string
  readonly limit_fen: number
  readonly amount_fen: number
  readonly ttl_seconds: number
}

export function reserveSourceCapacity(
  payload: SourceReservePayload,
  idempotencyKey: string
): Promise<boolean> {
  return http.post<boolean>('/v1/admin/source/reserve', payload, { idempotencyKey })
}

/** 场景权限（SourceScenePO）：opened 0=未开通 1=已开通，回执号由渠道下发。 */
export interface SourceSceneView {
  readonly source_no: string
  readonly scene_code: string
  readonly opened: number
  /** §4.3 三态：NONE / APPLIED_PENDING_RECEIPT / OPENED；待回执不得显示为已开通。 */
  readonly apply_status?: string | null
  readonly receipt_no: string | null
  readonly opened_at: string | null
  readonly expire_at: string | null
}

export function fetchSourceScenes(sourceNo: string): Promise<SourceSceneView[]> {
  return http.get<SourceSceneView[]>('/v1/admin/source/scenes', { source_no: sourceNo })
}

export interface SourceScenePayload {
  readonly source_no: string
  readonly scene_code: string
  readonly opened: number
  readonly receipt_no?: string
  readonly expire_at?: string
}

export function saveSourceScene(
  payload: SourceScenePayload,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/source/scene', payload, { idempotencyKey })
}

/** AppID 绑定（SourceAppidPO）。 */
export interface SourceAppidView {
  readonly source_no: string
  readonly sp_appid: string | null
  readonly sub_appid: string | null
  readonly bind_status: string | null
  readonly bound_at: string | null
}

export function fetchSourceAppids(sourceNo: string): Promise<SourceAppidView[]> {
  return http.get<SourceAppidView[]>('/v1/admin/source/appids', { source_no: sourceNo })
}

export interface SourceAppidPayload {
  readonly source_no: string
  readonly sp_appid: string
  readonly sub_appid?: string
  readonly bind_status: string
}

export function saveSourceAppid(
  payload: SourceAppidPayload,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/source/appid', payload, { idempotencyKey })
}

/** 接入参数（ParamView）：密钥与证书只回末 4 位，明文只在提交时上行。 */
export interface SourceParamView {
  readonly source_no: string
  readonly sp_mch_no: string | null
  readonly key_tail: string | null
  readonly cert_expire_at: string | null
  readonly notify_url: string | null
  readonly timeout_ms: number | null
  readonly retry_times: number | null
  readonly param_version: string | null
}

export function fetchSourceParam(sourceNo: string): Promise<SourceParamView> {
  return http.get<SourceParamView>('/v1/admin/source/param', { source_no: sourceNo })
}

export interface SourceParamPayload {
  readonly source_no: string
  readonly sp_mch_no: string
  readonly key_plain?: string
  readonly cert_plain?: string
  readonly cert_expire_at?: string
  readonly notify_url: string
  readonly timeout_ms: number
  readonly retry_times: number
  readonly param_version: string
}

export function saveSourceParam(
  payload: SourceParamPayload,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/source/param', payload, { idempotencyKey })
}

/** 健康看板（SourceHealthPO）：unknown_ratio 必须与 success_rate 同屏。 */
export interface SourceHealthView {
  readonly source_no: string
  readonly stat_date: string
  readonly sample_cnt: number | null
  readonly success_rate: number | null
  readonly avg_cost_ms: number | null
  readonly fail_top5_json: string | null
  readonly unknown_ratio: number | null
  readonly quota_warn: number | null
}

export function fetchSourceHealth(sourceNo: string): Promise<SourceHealthView[]> {
  return http.get<SourceHealthView[]>('/v1/admin/source/health', { source_no: sourceNo })
}

/** 成本版本（CostVersionPO）：可见范围决定谁能看到，平台侧只读比对。 */
export interface SourceCostVersionView {
  readonly source_no: string
  readonly channel_code: string | null
  readonly version_no: string
  readonly effective_from: string | null
  readonly items_json: string | null
  readonly status: string | null
  readonly approved_by: string | null
  readonly visible_scope: string | null
}

export function fetchSourceCostVersions(sourceNo: string): Promise<SourceCostVersionView[]> {
  return http.get<SourceCostVersionView[]>('/v1/admin/source/cost-versions', {
    source_no: sourceNo
  })
}

export interface SourceCostVersionPayload {
  readonly channel_code: string
  readonly source_no: string
  readonly version_no: string
  readonly effective_from: string
  readonly items_json: string
  readonly approved_by?: string
  readonly visible_scope?: string
}

export function saveSourceCostVersion(
  payload: SourceCostVersionPayload,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/source/cost-version', payload, { idempotencyKey })
}

/* ------------------------------------------------------------------ *
 * §4.10.2 编辑 / §4.10.3 批量动作
 * ------------------------------------------------------------------ */

export interface SourceUpdatePayload {
  readonly source_no: string
  readonly source_name: string
  readonly remark?: string
  readonly cost_version_ref?: string
  readonly credential_ref?: string
  readonly timeout_ms?: number
  readonly retry_times?: number
  readonly close_seconds?: number
}

/** 编辑号源：归属/渠道/通道商模式不可改（后端传不同值会拒绝，请走迁移）。 */
export function updateAdminSource(
  payload: SourceUpdatePayload,
  idempotencyKey: string
): Promise<SourceView> {
  return http.post<SourceView>('/v1/admin/source/update', payload, { idempotencyKey })
}

/** 批量动作单条结果：失败项必须展示，不合并成"批量成功"。 */
export interface SourceBatchResult {
  readonly source_no: string
  readonly success: boolean
  readonly message: string
}

/** §4.10.3 批量摘路由：写 route_disabled=1，号源不停用。 */
export function batchRemoveSourceRoute(
  sourceNos: readonly string[],
  reason: string,
  idempotencyKey: string
): Promise<SourceBatchResult[]> {
  return http.post<SourceBatchResult[]>(
    '/v1/admin/source/route-remove/batch',
    { source_nos: sourceNos, reason },
    { idempotencyKey }
  )
}

/** §4.10.3 批量通知负责人：通知服务不可用时逐条失败。 */
export function batchNotifySourceOwners(
  sourceNos: readonly string[],
  message: string,
  idempotencyKey: string
): Promise<SourceBatchResult[]> {
  return http.post<SourceBatchResult[]>(
    '/v1/admin/source/notify/batch',
    { source_nos: sourceNos, message },
    { idempotencyKey }
  )
}
