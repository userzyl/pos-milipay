import type { PageResult, QueryParams } from '@pos-web/request'
import { http } from './instance'

/** 开放应用视图（运行时 snake_case，不含密钥明文）。 */
export interface AppView {
  readonly app_id: string
  readonly tenant_id: string
  readonly mch_no: string
  readonly app_name: string
  readonly status: string
  readonly sign_type: string
  readonly webhook_status: string | null
}

export function fetchOpenApps(query: QueryParams): Promise<PageResult<AppView>> {
  return http.getPage<AppView>('/v1/admin/open/apps', query)
}

export function fetchOpenAppDetail(tenantId: string, appId: string): Promise<AppView> {
  return http.get<AppView>('/v1/admin/open/apps/detail', {
    tenant_id: tenantId,
    app_id: appId
  })
}

export function changeOpenAppStatus(
  payload: { tenant_id: string; app_id: string; status: string },
  idempotencyKey: string
): Promise<AppView> {
  return http.post<AppView>('/v1/admin/open/apps/status', payload, { idempotencyKey })
}
