import { http } from './instance'

/** 路由规则（运行时 snake_case）。 */
export interface RouteRule {
  readonly id: number
  readonly rule_no: string
  readonly rule_name: string
  readonly priority: number
  readonly scene_code: string
  readonly category_code: string
  readonly amount_min: number | null
  readonly amount_max: number | null
  readonly region_code: string | null
  readonly target_json: string
  readonly version: string
  readonly effective_from: string | null
  readonly status: string
  readonly created_at: string
}

export interface RouteRulePayload {
  readonly id?: number
  readonly rule_no: string
  readonly rule_name: string
  readonly priority: number
  readonly scene_code: string
  readonly category_code: string
  readonly amount_min: number | null
  readonly amount_max: number | null
  readonly region_code: string | null
  readonly target_json: string
  readonly version: string
  readonly effective_from: string | null
  readonly status: string
}

export interface RouteDecisionPayload {
  readonly tenant_id: string
  readonly mch_no: string
  readonly channel_code: string
  readonly scene: string
  readonly category_code: string
  readonly amount_fen: number
  readonly request_key: string
}

export interface RouteDecisionView {
  readonly ok: boolean
  readonly selected_source: string | null
  readonly selected_channel_code: string | null
  readonly no_route_reason: string | null
  readonly candidates: readonly unknown[]
  readonly eliminated: readonly unknown[]
  readonly total_weight: number
  readonly elapsed_ms: number
}

export function fetchRouteRules(): Promise<RouteRule[]> {
  return http.get<RouteRule[]>('/v1/admin/route/rules')
}

export function fetchRouteRuleDetail(ruleNo: string): Promise<RouteRule> {
  return http.get<RouteRule>('/v1/admin/route/rules/detail', { rule_no: ruleNo })
}

export function saveRouteRule(payload: RouteRulePayload, idempotencyKey: string): Promise<void> {
  return http.post<void>('/v1/admin/route/rule', payload, { idempotencyKey })
}

export function decideRoute(payload: RouteDecisionPayload): Promise<RouteDecisionView> {
  return http.post<RouteDecisionView>('/v1/admin/route/decide', payload)
}

/** 号源权重：同场景内按权重分流，0 表示不分流。 */
export interface RouteWeight {
  readonly id: number | null
  readonly source_no: string
  readonly weight: number
  readonly version: string | null
  readonly effective_from: string | null
  readonly status: string
}

export type RouteWeightPayload = Omit<RouteWeight, 'id'> & { readonly id?: number | null }

/** 降级开关：`recovered_at` 为空表示仍在降级中。 */
export interface RouteDegrade {
  readonly id: number
  readonly switch_code: string
  readonly scope_type: string
  readonly scope_value: string
  readonly level: string
  readonly reason: string | null
  readonly triggered_by: string | null
  readonly triggered_at: string | null
  readonly recovered_at: string | null
  readonly recover_reason: string | null
  readonly auto_recover: number
}

export interface RouteDegradePayload {
  readonly switch_code: string
  readonly scope_type: string
  readonly scope_value: string
  readonly level: string
  readonly reason: string
  readonly auto_recover: number
}

export function fetchRouteWeights(): Promise<RouteWeight[]> {
  return http.get<RouteWeight[]>('/v1/admin/route/weights')
}

export function saveRouteWeight(
  payload: RouteWeightPayload,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/route/weight', payload, { idempotencyKey })
}

export function fetchRouteDegrades(): Promise<RouteDegrade[]> {
  return http.get<RouteDegrade[]>('/v1/admin/route/degrades')
}

export function degradeRoute(payload: RouteDegradePayload, idempotencyKey: string): Promise<void> {
  return http.post<void>('/v1/admin/route/degrade', payload, { idempotencyKey })
}

export function recoverRoute(
  payload: { id: number; reason: string },
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/route/recover', payload, { idempotencyKey })
}

export function changeRouteRuleStatus(
  payload: { rule_no: string; status: string },
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/route/rules/status', payload, { idempotencyKey })
}
