import type { QueryParams } from '@pos-web/request'
import { http } from './instance'

/**
 * 地区（省 / 市 / 区县）数据。
 *
 * 三个使用场景：
 *   1. 商户进件填经营地址
 *   2. 门店填所在城市
 *   3. 号源按区域分配（这个决定了交易走哪个号源）
 *
 * 所以地区必须是**标准化数据**而不是自由文本 —— 否则"广东省/广东/粤"三种写法
 * 会让"按区域统计""按城市路由"这类事没法做。
 *
 * ## 关于"只有示例数据"
 *
 * 后端目前没有地区端点（冻结面），这里先用 fixtures 把数据模型与页面立起来；
 * 后端接上后只换数据源，页面不动。页面上会明示"示例数据"，避免被当作权威清单。
 */

/** 地区节点。 */
export interface RegionView {
  /** 国标 6 位行政区划代码。 */
  readonly code: string
  readonly name: string
  /** 1=省 2=市 3=区县。 */
  readonly level: 1 | 2 | 3
  /** 上级代码；省级为空串。 */
  readonly parent_code: string
  readonly enabled: boolean
  readonly sort_no: number
  /** 是否港澳台（影响证件与地址填写规则）。 */
  readonly sar: boolean
}

/** 级联选择用的树节点。 */
export interface RegionTreeNode extends RegionView {
  children?: readonly RegionTreeNode[]
}

export interface RegionSavePayload {
  code: string
  name: string
  level: 1 | 2 | 3
  parent_code: string
  enabled?: boolean
  sort_no?: number
  sar?: boolean
}

export function fetchRegions(query: QueryParams): Promise<RegionView[]> {
  return http.get<RegionView[]>('/v1/admin/regions', query)
}

export function fetchRegionTree(): Promise<RegionTreeNode[]> {
  return http.get<RegionTreeNode[]>('/v1/admin/regions/tree')
}

export function saveRegion(payload: RegionSavePayload, idempotencyKey: string): Promise<RegionView> {
  return http.post<RegionView>('/v1/admin/regions/save', payload, { idempotencyKey })
}

export function setRegionStatus(
  code: string,
  enabled: boolean,
  idempotencyKey: string
): Promise<RegionView> {
  return http.post<RegionView>('/v1/admin/regions/status', { code, enabled }, { idempotencyKey })
}

/** 层级中文名（列表与表单共用）。 */
export const REGION_LEVEL_LABEL: Readonly<Record<number, string>> = {
  1: '省 / 直辖市',
  2: '市',
  3: '区 / 县'
}
