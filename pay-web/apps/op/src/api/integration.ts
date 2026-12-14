import { http } from './instance'

/**
 * 接口配置与联调清单（需求 §4.13.7、§4.10.1，P-OP-22）。
 *
 * 两条硬规则决定了这一页的形状：
 * 1. **配置只读 + 变更走审批**：运营不允许直接改生产接口路径。
 *    所以页面上没有"保存"按钮，只有"提交变更审批"。
 * 2. **未过联调清单的号源不得上线**：
 *    联调项逐条标 PASSED / TESTING / PENDING，全部 PASSED 才允许把号源
 *    从 `NOT_EFFECTIVE` 推到 `EFFECTIVE`。前端算这个"是否可上线"的结论，
 *    但只是提前拦——最终判定在服务端。
 */

/** 号源接入参数（只读视图）。密钥与证书只回掩码。 */
export interface IntegrationParam {
  readonly source_no: string
  readonly sp_mch_no: string
  readonly key_mask: string
  readonly cert_mask: string
  readonly cert_expire_at: string
  readonly notify_url: string
  readonly timeout_ms: number
  readonly retry_times: number
  readonly close_minutes: number
  readonly param_version: string
  readonly last_modified_by: string
  readonly last_modified_at: string
  /** 服务端恒为 true：配置只读，改配置走审批单（§4.10.1 接口配置查看）。 */
  readonly readonly: boolean
}

export interface IntegrationItem {
  readonly item_no: string
  readonly channel_code: string
  readonly item: string
  readonly env: string
  readonly status: string
  readonly owner: string
}

export function fetchIntegrationParams(sourceNo: string): Promise<IntegrationParam> {
  return http.get<IntegrationParam>('/v1/admin/source/param', { source_no: sourceNo })
}

export function fetchIntegrationItems(query: {
  readonly channel_code?: string
  readonly status?: string
}): Promise<IntegrationItem[]> {
  return http.get<IntegrationItem[]>('/v1/admin/channel/integration', { ...query })
}

export interface ParamChangePayload {
  readonly source_no: string
  readonly notify_url: string
  readonly timeout_ms: number
  readonly retry_times: number
  readonly reason: string
}

export interface ParamChangeResult {
  readonly source_no: string
  readonly status: string
  readonly notice: string
}

/**
 * 提交接口配置变更。
 *
 * 返回 `PENDING_APPROVAL` 而不是新配置——**变更不立即生效**，
 * 生效时点可选"立即 / 次日 00:00"，且变更前要做沙箱连通性自检（§4.10.1）。
 * 页面必须把"已提交审批"与"已生效"分开说，不能写"保存成功"（08 §8.3）。
 */
export function submitParamChange(
  payload: ParamChangePayload,
  idempotencyKey: string
): Promise<ParamChangeResult> {
  return http.post<ParamChangeResult>('/v1/admin/source/param', payload, { idempotencyKey })
}

/** 联调清单验收结论（纯函数）。 */
export interface GoLiveReadiness {
  readonly passed: number
  readonly total: number
  readonly ready: boolean
  readonly blockers: readonly string[]
}

/**
 * 上线就绪判定：**未过联调清单的号源不得上线**。
 *
 * 只认 `PASSED`。`TESTING` 与 `PENDING` 都算未通过——"渠道说可以了"
 * 不能替代联调清单（§4.13.7 禁止项原话）。
 */
export function evaluateReadiness(items: readonly IntegrationItem[]): GoLiveReadiness {
  const passed = items.filter((item) => item.status === 'PASSED')
  const blockers = items
    .filter((item) => item.status !== 'PASSED')
    .map(
      (item) =>
        `${item.item_no}「${item.item}」（${item.env}）：${
          item.status === 'TESTING' ? '联调中，未出结论' : '尚未开始'
        }`
    )
  return {
    passed: passed.length,
    total: items.length,
    ready: items.length > 0 && blockers.length === 0,
    blockers
  }
}

export const INTEGRATION_STATUS_LABEL: Readonly<Record<string, string>> = {
  PASSED: '已通过',
  TESTING: '联调中',
  PENDING: '未开始'
}

/** 上线四要素（§4.4）：与联调清单配合，缺任一项都不进路由候选集。 */
export const GO_LIVE_FACTORS: readonly string[] = [
  '渠道建档完成且适配器已实现',
  '通道商协议登记完成',
  '号源已建且凭证已装配并激活',
  '场景回执已取得（逐渠道逐场景登记版本号）'
]
