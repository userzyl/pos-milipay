/**
 * 统一信封（02/12 §2.3）。
 *
 * 服务端全局 Jackson 使用 SNAKE_CASE，因此字段名保持 request_id / trace_id 原样，
 * 不得在前端转换为 requestId（F12 §1.3：DTO 字段名是契约的一部分）。
 */

export const SUCCESS_CODE = '0'

export type ErrorAction = 'RETRY' | 'SWITCH_PAYMENT_METHOD' | 'CONTACT_SUPPORT' | 'RELOGIN' | 'NONE'

/** 成功信封。`data` 可以为 null（例如 ResultVoid）。 */
export interface ApiEnvelope<T> {
  readonly code: string
  readonly message: string
  readonly request_id: string
  readonly data: T
  readonly trace_id?: string
}

/** 失败信封：HTTP 状态只表达传输语义，业务语义在 code（02/12 §2.3、§5）。 */
export interface ApiErrorEnvelope {
  readonly code: string
  readonly message: string
  readonly request_id?: string
  readonly trace_id?: string
  readonly retryable?: boolean
  readonly action?: ErrorAction | string
  readonly doc_url?: string
}

export function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null
}

/** 是否统一信封：至少具备字符串 code 与 message。 */
export function isApiEnvelope(value: unknown): value is ApiEnvelope<unknown> | ApiErrorEnvelope {
  return isRecord(value) && typeof value.code === 'string' && typeof value.message === 'string'
}

export function isSuccessEnvelope(value: unknown): value is ApiEnvelope<unknown> {
  return isApiEnvelope(value) && value.code === SUCCESS_CODE && 'data' in value
}
