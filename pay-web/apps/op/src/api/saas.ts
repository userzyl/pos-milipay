import type { PageResult, QueryParams } from '@pos-web/request'
import { http } from './instance'

/** 套餐（运行时 snake_case）。 */
export interface SaasPlan {
  readonly id: number
  readonly plan_no: string
  readonly plan_name: string
  readonly tier: string
  readonly quota_txn: number
  readonly quota_mch: number
  readonly quota_source: number | null
  readonly feature_json: string | null
  /** 套餐可使用的菜单编码集合（逗号分隔）。 */
  readonly menu_codes?: string | null
  readonly sla_level: string
  readonly support_level: string
  readonly price: number
  readonly status: string
}

export interface SaasPlanRequest {
  readonly id?: number
  readonly plan_no: string
  readonly plan_name: string
  readonly tier: string
  readonly quota_txn: number
  readonly quota_mch: number
  readonly quota_source: number | null
  readonly feature_json: string | null
  /** 套餐可使用的菜单编码集合（逗号分隔）。 */
  readonly menu_codes?: string | null
  readonly sla_level: string
  readonly support_level: string
  readonly price: number
  readonly status: string
}

/** 租户生命周期（运行时 snake_case）。 */
export interface TenantLifecycle {
  readonly lifecycle_no: string
  readonly tenant_id: string
  readonly tenant_name?: string | null
  readonly tenant_type: string
  readonly contact_name?: string | null
  readonly contact_mobile?: string | null
  readonly account_count?: number | null
  readonly status: string
  readonly trial_start_at: string | null
  readonly trial_end_at: string | null
  readonly expire_at?: string | null
  readonly activated_at: string | null
  readonly arrears_since: string | null
  readonly frozen_at: string | null
  readonly closed_at: string | null
  readonly purge_due_at: string | null
  readonly close_reason: string | null
  readonly onboard_channel: string
  readonly owner_staff: string | null
  readonly plan_no: string | null
  readonly remark: string | null
}

/** 租户新增/修改请求（运行时 snake_case）。 */
export interface TenantSaveRequest {
  readonly tenant_id: string
  readonly tenant_name: string
  readonly tenant_type: string
  readonly plan_no: string | null
  readonly contact_name: string | null
  readonly contact_mobile: string | null
  readonly account_count: number | null
  readonly expire_at: string | null
  readonly trial_end: string | null
  readonly onboard_channel: string
  readonly owner_staff: string | null
  readonly remark: string | null
}

/** SaaS 账单（运行时 snake_case）。 */
export interface SaasBill {
  readonly bill_no: string
  readonly tenant_id: string
  readonly period: string
  readonly plan_no: string
  readonly amount: number
  readonly discount: number
  readonly payable: number
  readonly status: string
  readonly due_at: string
  readonly paid_at: string | null
}

export function fetchPlans(): Promise<SaasPlan[]> {
  return http.get<SaasPlan[]>('/v1/admin/govern/plans')
}

export function fetchPlanDetail(planNo: string): Promise<SaasPlan> {
  return http.get<SaasPlan>('/v1/admin/govern/plans/detail', { plan_no: planNo })
}

export function savePlan(payload: SaasPlanRequest, idempotencyKey: string): Promise<SaasPlan> {
  return http.post<SaasPlan>('/v1/admin/govern/plans', payload, { idempotencyKey })
}

export function fetchTenants(query: QueryParams): Promise<PageResult<TenantLifecycle>> {
  return http.getPage<TenantLifecycle>('/v1/admin/govern/tenants', query)
}

export function fetchTenantDetail(tenantId: string): Promise<TenantLifecycle> {
  return http.get<TenantLifecycle>('/v1/admin/govern/tenants/detail', { tenant_id: tenantId })
}

export function closeTenant(
  payload: { tenant_id: string; approval_no: string },
  idempotencyKey: string
): Promise<TenantLifecycle> {
  return http.post<TenantLifecycle>('/v1/admin/govern/tenants/close', payload, {
    idempotencyKey
  })
}

export function createTenant(
  payload: TenantSaveRequest,
  idempotencyKey: string
): Promise<TenantLifecycle> {
  return http.post<TenantLifecycle>('/v1/admin/govern/tenants/create', payload, {
    idempotencyKey
  })
}

export function updateTenant(
  payload: TenantSaveRequest,
  idempotencyKey: string
): Promise<TenantLifecycle> {
  return http.post<TenantLifecycle>('/v1/admin/govern/tenants/update', payload, {
    idempotencyKey
  })
}

export function deleteTenant(tenantId: string, idempotencyKey: string): Promise<boolean> {
  return http.post<boolean>(
    '/v1/admin/govern/tenants/delete',
    { tenant_id: tenantId },
    { idempotencyKey }
  )
}

export function fetchBills(query: QueryParams): Promise<PageResult<SaasBill>> {
  return http.getPage<SaasBill>('/v1/admin/govern/saas/bills', query)
}

export function fetchBillDetail(tenantId: string, billNo: string): Promise<SaasBill> {
  return http.get<SaasBill>('/v1/admin/govern/saas/bills/detail', {
    tenant_id: tenantId,
    bill_no: billNo
  })
}

export function markBillPaid(
  payload: { tenant_id: string; bill_no: string; reason?: string },
  idempotencyKey: string
): Promise<SaasBill> {
  return http.post<SaasBill>('/v1/admin/govern/saas/bill/paid', payload, {
    idempotencyKey
  })
}
