import type { PageResult, QueryParams } from '@pos-web/request'
import { http } from './instance'

/** 服务商视图（运行时 snake_case）。 */
export interface SpView {
  readonly sp_no: string
  readonly tenant_id: string
  readonly sp_name: string
  readonly status: string
  readonly agent_level: number
  readonly parent_sp_no: string | null
  readonly guarantee_amount: number
  readonly contact_mobile_mask: string | null
}

export function fetchServiceProviders(query: QueryParams): Promise<PageResult<SpView>> {
  return http.getPage<SpView>('/v1/admin/sp', query)
}

export function fetchServiceProviderDetail(tenantId: string, spNo: string): Promise<SpView> {
  return http.get<SpView>('/v1/admin/sp/detail', { tenant_id: tenantId, sp_no: spNo })
}

export function reviewServiceProvider(
  payload: { tenant_id: string; no: string; status: string },
  idempotencyKey: string
): Promise<SpView> {
  return http.post<SpView>('/v1/admin/sp/review', payload, { idempotencyKey })
}
