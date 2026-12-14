import { http } from './instance'

/** 渠道视图（运行时 snake_case，§4.10.1 列表列）。 */
export interface ChannelView {
  readonly channel_code: string
  readonly channel_name: string
  readonly channel_type: string
  readonly coop_level: string
  readonly status: string
  readonly sort_no: number
  readonly access_mode?: string | null
  readonly adapter_ready?: boolean | null
  readonly source_count?: number | null
  readonly online_source_count?: number | null
  readonly success_rate_bp?: number | null
  readonly api_version?: string | null
  readonly cert_expire_date?: string | null
  readonly maintain_window?: string | null
  readonly merchant_no?: string | null
  readonly channel_status?: string | null
}

export function fetchChannels(query?: {
  readonly status?: string
  readonly access_mode?: string
  readonly keyword?: string
}): Promise<ChannelView[]> {
  return http.get<ChannelView[]>('/v1/admin/channel/list', query)
}

export function fetchChannelDetail(channelCode: string): Promise<ChannelView> {
  return http.get<ChannelView>('/v1/admin/channel/detail', { channel_code: channelCode })
}

export function changeChannelStatus(
  payload: { channel_code: string; status: string },
  idempotencyKey: string
): Promise<ChannelView> {
  return http.post<ChannelView>('/v1/admin/channel/status', payload, { idempotencyKey })
}

/** 渠道能力矩阵（渠道级事实，号源只能在其子集内开通）。 */
export interface ChannelCapability {
  readonly id: number | null
  readonly channel_code: string
  readonly scene_code: string
  readonly supported: number
  readonly limit_tier: string | null
  readonly settle_mode: string | null
  readonly version: string | null
  readonly effective_from: string | null
}

export type ChannelCapabilityPayload = Omit<ChannelCapability, 'id'> & {
  readonly id?: number | null
}

/** 行业类目（MCC）：费率下限/上限、日限额、是否禁入。 */
export interface ChannelCategory {
  readonly id: number | null
  readonly category_code: string
  readonly category_name: string
  readonly mcc: string | null
  readonly parent_code: string | null
  readonly rate_floor: number | null
  readonly rate_cap: number | null
  readonly limit_daily: number | null
  readonly forbidden: number
  readonly status: string
}

export type ChannelCategoryPayload = Omit<ChannelCategory, 'id'> & { readonly id?: number | null }

/** 渠道原始状态 → 平台状态映射；retryable=1 表示可重试。 */
export interface ChannelStatusMap {
  readonly id: number | null
  readonly channel_code: string
  readonly raw_code: string
  readonly platform_status: string
  readonly retryable: number
  readonly mapped_version: string | null
  readonly reason: string | null
  readonly effective_from: string | null
}

export type ChannelStatusMapPayload = Omit<ChannelStatusMap, 'id'> & {
  readonly id?: number | null
}

/** 渠道维护窗口：窗口内路由应主动绕行。 */
export interface ChannelMaintainWindow {
  readonly id: number | null
  readonly channel_code: string
  readonly window_start: string
  readonly window_end: string
  readonly scope_json: string | null
  readonly reason: string | null
  readonly status: string
}

export type ChannelMaintainWindowPayload = Omit<ChannelMaintainWindow, 'id'> & {
  readonly id?: number | null
}

export function fetchChannelCapabilities(channelCode: string): Promise<ChannelCapability[]> {
  return http.get<ChannelCapability[]>('/v1/admin/channel/capabilities', {
    channel_code: channelCode
  })
}

export function saveChannelCapability(
  payload: ChannelCapabilityPayload,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/channel/capability', payload, { idempotencyKey })
}

export function fetchChannelCategories(): Promise<ChannelCategory[]> {
  return http.get<ChannelCategory[]>('/v1/admin/channel/categories')
}

export function saveChannelCategory(
  payload: ChannelCategoryPayload,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/channel/category', payload, { idempotencyKey })
}

export function fetchChannelStatusMaps(channelCode: string): Promise<ChannelStatusMap[]> {
  return http.get<ChannelStatusMap[]>('/v1/admin/channel/status-map', {
    channel_code: channelCode
  })
}

export function saveChannelStatusMap(
  payload: ChannelStatusMapPayload,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/channel/status-map', payload, { idempotencyKey })
}

export function fetchChannelMaintainWindows(channelCode: string): Promise<ChannelMaintainWindow[]> {
  return http.get<ChannelMaintainWindow[]>('/v1/admin/channel/maintain-window', {
    channel_code: channelCode
  })
}

export function saveChannelMaintainWindow(
  payload: ChannelMaintainWindowPayload,
  idempotencyKey: string
): Promise<void> {
  return http.post<void>('/v1/admin/channel/maintain-window', payload, { idempotencyKey })
}
