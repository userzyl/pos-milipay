/**
 * 前端唯一错误类型（F11 §6.2、F12 §4.2）。
 *
 * 保留 code / retryable / action / request_id / trace_id / doc_url，
 * 页面与组件只按这些字段分支，不解析 message 文案。
 */

import {
  actionForCode,
  isPermissionTypeCode,
  parseErrorCode,
  type ErrorAction
} from '@pos-web/shared'

export type ApiErrorKind = 'business' | 'envelope' | 'network'

export interface ApiErrorInit {
  readonly code: string
  readonly message: string
  readonly httpStatus?: number
  readonly retryable?: boolean
  readonly action?: ErrorAction | string
  readonly requestId?: string
  readonly traceId?: string
  readonly docUrl?: string
  readonly kind?: ApiErrorKind
  readonly cause?: unknown
}

export class ApiError extends Error {
  readonly code: string
  readonly httpStatus: number
  readonly retryable: boolean
  readonly action: ErrorAction | string
  readonly requestId?: string
  readonly traceId?: string
  readonly docUrl?: string
  readonly kind: ApiErrorKind

  constructor(init: ApiErrorInit) {
    super(init.message)
    this.name = 'ApiError'
    this.code = init.code
    this.httpStatus = init.httpStatus ?? 0
    this.retryable = init.retryable ?? false
    this.action = init.action ?? actionForCode(init.code)
    this.requestId = init.requestId
    this.traceId = init.traceId
    this.docUrl = init.docUrl
    this.kind = init.kind ?? 'business'
  }

  /** 参数错：定位到字段，不弹全局提示。 */
  get isParamError(): boolean {
    return parseErrorCode(this.code)?.type === '1'
  }

  /** 权限拒：必须按类型位 3 判断，不用 HTTP 403。 */
  get isPermissionError(): boolean {
    return isPermissionTypeCode(this.code)
  }

  /** 资源不存在或横向越权同形；与 403 一样不暴露资源存在性。 */
  get isHidden(): boolean {
    return this.httpStatus === 404 || this.code === '70300002'
  }

  get isSessionExpired(): boolean {
    return this.code === '70300005'
  }
}
