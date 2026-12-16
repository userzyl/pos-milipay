import { http } from './instance'

/**
 * 运营端工作台聚合视图（对齐需求 §1.4 P0 九节点）。
 *
 * 铁律：**聚合逻辑在服务端（fixtures handler）**，页面只渲染。
 * 页面不做任何求和、除算、比例换算——金额一律拿 `*_display`（H2）。
 */

/** 九节点三态：健康 / 告警 / 异常。与订单状态无关，不复用 `StatusTone`。 */
export type ChainNodeState = 'healthy' | 'alert' | 'error'

export interface WorkbenchKpi {
  readonly key: 'today_amount' | 'success_count' | 'pending_settle' | 'in_transit'
  readonly label: string
  /** 已格式化串；金额不带 ¥ 符号（视觉规范 A10），单位走 `unit`。 */
  readonly value: string
  readonly unit: string
  readonly hint: string
  readonly tone: 'up' | 'down' | 'warn' | 'neutral'
}

export interface ChainNode {
  /** 节点序号 1–9，对应需求 §1.4 的九节点顺序，不可重排。 */
  readonly node_no: number
  readonly name: string
  readonly state: ChainNodeState
  /** 该节点的关键数字（已是可读串）。 */
  readonly metric: string
  /** 补充说明：失守时写清"钱和单去了哪"，不是"记录日志"。 */
  readonly detail: string
  /** 点击跳转目标页面路径。 */
  readonly target_path: string
  readonly target_label: string
}

export interface WorkbenchTodo {
  readonly key: string
  readonly label: string
  readonly count: number
  /** 无权限即不出现（H4）；组件用 `auth.can(permission)` 做减法。 */
  readonly permission: string
  readonly path: string
  readonly hint: string
}

/** 最近异常：`unknown` 必须排最前（需求 §8.1：只看成功率会被未知态掩盖）。 */
export type ExceptionState = 'unknown' | 'pending' | 'failed'

export interface WorkbenchException {
  readonly no: string
  readonly kind: 'payment' | 'reconDiff'
  readonly status_code: string
  readonly state: ExceptionState
  readonly title: string
  readonly amount_display: string
  readonly occurred_at: string
  readonly owner: string
  readonly path: string
}

export interface WorkbenchSnapshot {
  readonly generated_at: string
  readonly kpi: readonly WorkbenchKpi[]
  readonly chain: readonly ChainNode[]
  readonly todos: readonly WorkbenchTodo[]
  readonly exceptions: readonly WorkbenchException[]
  /** 今日成功交易的渠道分布：条形长度按笔数，金额走 `amount_display`。 */
  readonly channel_split: readonly ChannelSplitItem[]
  /** 近 7 日趋势（服务端聚合；后端未提供时前端整块不渲染）。 */
  readonly trend?: WorkbenchTrend
  /** 今日支付成功率（服务端聚合；后端未提供时整块不渲染）。 */
  readonly success?: WorkbenchSuccess
}

export interface WorkbenchTrendPoint {
  readonly label: string
  /** 已格式化串，如 `12,480.00`；页面不再换算。 */
  readonly display: string
  /** 仅用于画高度，单位与 `metric` 一致（当前为分）。 */
  readonly value: number
}

export interface WorkbenchTrend {
  readonly title: string
  /** 指标说明，如「交易额（元）」。 */
  readonly metric: string
  readonly points: readonly WorkbenchTrendPoint[]
}

export interface WorkbenchSuccess {
  /** 已格式化占比串，如 `98.2%`。 */
  readonly rate: string
  readonly success: number
  readonly total: number
  readonly unknown: number
  readonly hint: string
}

export interface ChannelSplitItem {
  readonly channel_code: string
  readonly channel_name: string
  readonly count: number
  readonly amount_display: string
  /** 未回执笔数：与成功笔数并看，避免"成功率看着还行"的误判。 */
  readonly unknown_count: number
  /** 今日该渠道全部下单（含失败与未知态），用于成功率分母；比率仍由服务端算好下发。 */
  readonly total_count?: number
  /** 已格式化的成功率串，如 `87.5%`；分母含失败与未知态，页面不再换算。 */
  readonly success_rate?: string
}

export function fetchWorkbench(): Promise<WorkbenchSnapshot> {
  return http.get<WorkbenchSnapshot>('/v1/admin/workbench')
}
