import type { QueryParams } from '@pos-web/request'
import { http } from './instance'

/**
 * 白标域名（商户/服务商用自己域名访问收银台与门户）。
 *
 * 域名归属必须通过 TXT 记录验证 —— 否则任何人都能把别人的域名指向自己的收银台。
 * 状态显示走字典 `whitelabelStatus`（PENDING/ACTIVE/FAILED/DISABLED）。
 */

export interface WhitelabelView {
  readonly domain: string
  readonly domain_type: string
  readonly cert_expire_at: string
  readonly status: string
  readonly brand_title: string
  readonly logo_url: string
  readonly txt_record_name: string
  readonly txt_record_value: string
  readonly created_at: string
}

export interface WhitelabelSavePayload {
  domain: string
  domain_type: string
  cert_expire_at?: string
  brand_title?: string
  logo_url?: string
}

export function fetchWhitelabels(query: QueryParams): Promise<WhitelabelView[]> {
  return http.get<WhitelabelView[]>('/v1/admin/whitelabel/list', query)
}

export function saveWhitelabel(
  payload: WhitelabelSavePayload,
  idempotencyKey: string
): Promise<WhitelabelView> {
  return http.post<WhitelabelView>('/v1/admin/whitelabel/save', payload, { idempotencyKey })
}

export function verifyWhitelabel(
  domain: string,
  idempotencyKey: string
): Promise<WhitelabelView> {
  return http.post<WhitelabelView>('/v1/admin/whitelabel/verify', { domain }, { idempotencyKey })
}

export function setWhitelabelStatus(
  domain: string,
  enabled: boolean,
  idempotencyKey: string
): Promise<WhitelabelView> {
  return http.post<WhitelabelView>('/v1/admin/whitelabel/status', { domain, enabled }, { idempotencyKey })
}

/** 白标域名类型（收银台 / 商户门户 / 接口域名）。 */
export const WHITELABEL_DOMAIN_TYPES: ReadonlyArray<{ value: string; label: string; hint: string }> = [
  { value: 'CASHIER', label: '收银台域名', hint: '顾客扫码后看到的支付页面' },
  { value: 'PORTAL', label: '商户门户域名', hint: '商户登录与对账用的后台' },
  { value: 'API', label: '接口域名', hint: '商户服务端调起支付用的接口地址' }
]
