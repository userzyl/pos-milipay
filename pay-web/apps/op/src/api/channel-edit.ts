import { http } from './instance'

/**
 * 渠道新建与编辑（需求 §4.10.1，P-OP-17）。
 *
 * 三条不可改的字段在这一层就写进类型注释，界面据此禁用并解释原因：
 * 渠道编码、渠道类型、SPI 适配器实现 —— 要换只能新建渠道再迁移号源（§4.8 精神）。
 *
 * 「适配器未实现」是渠道级事实，来源是服务端 `adapter_ready`，
 * 前端不自行推断（推断会把"配置缺失"误报成"系统故障"，与 §4.10.1 末段相反）。
 */

/** 渠道列表/详情视图（运行时 snake_case，含 §4.10.1 新增列）。 */
export interface ChannelAdminView {
  readonly channel_code: string
  readonly channel_name: string
  readonly channel_type: string
  readonly coop_level: string
  readonly status: string
  readonly sort_no: number
  /** 接入模式：直签 / 上游转接。 */
  readonly access_mode: string
  /** SPI 适配器是否已实现；false 时禁止新建号源。 */
  readonly adapter_ready: boolean
  readonly source_count: number
  readonly online_source_count: number
  readonly success_rate_bp: number
  readonly api_version: string
  readonly cert_expire_date: string
  readonly maintain_window: string
  readonly merchant_no: string | null
  readonly channel_status: 'ONLINE' | 'MAINTAIN' | 'OFFLINE'
}

/** 渠道类型枚举（§4.10.1 新建渠道必填项原文五选一）。 */
export const CHANNEL_TYPE_OPTIONS: readonly { readonly value: string; readonly label: string }[] = [
  { value: 'WECHAT', label: '微信' },
  { value: 'ALIPAY', label: '支付宝' },
  { value: 'UNIONPAY', label: '银联·银行' },
  { value: 'DCEP', label: '数字人民币' },
  { value: 'OTHER', label: '其他' }
]

export const ACCESS_MODE_OPTIONS: readonly { readonly value: string; readonly label: string }[] = [
  { value: 'DIRECT', label: '直签' },
  { value: 'TRANSIT', label: '上游转接' }
]

export function fetchChannelAdminList(): Promise<ChannelAdminView[]> {
  return http.get<ChannelAdminView[]>('/v1/admin/channel/list')
}

export interface ChannelCreatePayload {
  readonly channel_code: string
  readonly channel_name: string
  readonly channel_type: string
  readonly access_mode: string
  /** 归属通道商（签约主体，§4.1）。 */
  readonly merchant_no: string
  /** SPI 适配器实现标识；未实现时服务端落 `adapter_ready=false`。 */
  readonly adapter_impl: string
  readonly cost_version: string
  readonly maintain_window: string
  readonly settle_mode: string
}

export interface ChannelUpdatePayload {
  readonly channel_code: string
  readonly channel_name: string
  readonly maintain_window: string
  readonly cost_version: string
  readonly remark?: string
}

/**
 * 新建渠道。
 *
 * 创建即 `OFFLINE`、不进路由候选集（§4.10.1 原文）——
 * 「建档 ≠ 能收款」，页面必须把这句话说出来，否则运营会以为建完就能收钱。
 */
export function createChannel(
  payload: ChannelCreatePayload,
  idempotencyKey: string
): Promise<ChannelAdminView> {
  return http.post<ChannelAdminView>('/v1/admin/channel/create', payload, { idempotencyKey })
}

export function updateChannel(
  payload: ChannelUpdatePayload,
  idempotencyKey: string
): Promise<ChannelAdminView> {
  return http.post<ChannelAdminView>('/v1/admin/channel/update', payload, { idempotencyKey })
}

/**
 * 新建渠道前置校验。（纯函数，无 IO。）
 *
 * 只拦"一定错"的输入；渠道编码重复、类型冲突等服务端判定不在前端复刻——
 * 两处各写一遍的结果是界面上通过了、服务端拒绝，用户以为系统坏了。
 */
export function validateChannelDraft(draft: {
  readonly channel_code: string
  readonly channel_name: string
  readonly channel_type: string
  readonly access_mode: string
  readonly merchant_no: string
  readonly remainOnlyFields: readonly string[]
}): readonly string[] {
  const errors: string[] = []
  if (!/^[A-Z0-9_]{2,20}$/.test(draft.channel_code.trim())) {
    errors.push('渠道编码必须为 2–20 位大写字母/数字/下划线，且创建后不可修改')
  }
  if (!draft.channel_name.trim()) errors.push('渠道名称必填')
  if (!draft.channel_type) errors.push('渠道类型必选（创建后不可修改）')
  if (!draft.access_mode) errors.push('接入模式必选')
  if (!draft.merchant_no.trim()) errors.push('归属通道商必填：通道商是签约主体，渠道只是支付品牌与接口族')
  const missing = draft.remainOnlyFields.filter((item) => !item.trim())
  if (missing.length > 0) errors.push(`以下必填项为空：${missing.join('、')}`)
  return errors
}
