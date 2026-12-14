import axios from 'axios'
import type { AxiosAdapter, AxiosInstance, AxiosResponse } from 'axios'
import {
  CODE_TOKEN_EXPIRED,
  SUCCESS_CODE,
  clampPage,
  clampPageSize,
  createRequestId,
  isApiEnvelope,
  isRecord,
  type ApiEnvelope,
  type ErrorAction
} from '@pos-web/shared'
import { ApiError } from './api-error'

export type QueryParams = Readonly<Record<string, string | number | boolean | null | undefined>>

export interface PageResult<T> {
  readonly list: T[]
  readonly total: number
  readonly has_more: boolean
}

export interface SessionHandlers {
  /** 刷新会话；由 access 注入，请求层不认 store。 */
  readonly refreshSession?: () => Promise<void>
  /** 刷新失败后的统一登出回调。 */
  readonly onSessionExpired?: () => void
}

export interface HttpClientOptions extends SessionHandlers {
  readonly baseURL?: string
  readonly timeoutMs?: number
  /** 仅供单测注入；生产不传。 */
  readonly adapter?: AxiosAdapter
}

export interface RequestOptions {
  readonly idempotencyKey?: string
  readonly signal?: AbortSignal
  readonly headers?: Readonly<Record<string, string>>
}

export interface HttpClient {
  get<T>(url: string, params?: QueryParams, options?: RequestOptions): Promise<T>
  post<T>(url: string, body?: unknown, options?: RequestOptions): Promise<T>
  put<T>(url: string, body?: unknown, options?: RequestOptions): Promise<T>
  patch<T>(url: string, body?: unknown, options?: RequestOptions): Promise<T>
  delete<T>(url: string, options?: RequestOptions): Promise<T>
  getPage<T>(url: string, query?: QueryParams, options?: RequestOptions): Promise<PageResult<T>>
  /**
   * 下载二进制/文本文件（如结算单 CSV）。
   *
   * 这类接口不走统一信封，响应体就是文件本身，因此单独提供入口，
   * 仍带 X-Request-Id；非 2xx 时抛 ApiError 并附 request_id。
   */
  download(url: string, params?: QueryParams, options?: RequestOptions): Promise<Blob>
  setSessionHandlers(handlers: SessionHandlers): void
}

const AUTH_PATHS = ['/v1/auth/login', '/v1/auth/refresh', '/v1/auth/logout']

function isAuthPath(url: string): boolean {
  const path = url.split('?')[0] ?? url
  return AUTH_PATHS.includes(path)
}

const ERROR_ACTIONS: ReadonlySet<string> = new Set([
  'RETRY',
  'SWITCH_PAYMENT_METHOD',
  'CONTACT_SUPPORT',
  'RELOGIN',
  'NONE'
])

/** F15 G4：只认五个枚举值；未知 action 一律降级为 NONE，页面按通用提示处理。 */
function normalizeAction(value: unknown): ErrorAction {
  return typeof value === 'string' && ERROR_ACTIONS.has(value) ? (value as ErrorAction) : 'NONE'
}

function networkError(requestId: string, cause: unknown): ApiError {
  return new ApiError({
    code: 'NETWORK',
    message: '网络异常，请检查连接后重试',
    httpStatus: 0,
    retryable: true,
    action: 'RETRY',
    requestId,
    kind: 'network',
    cause
  })
}

/**
 * 创建 HTTP 客户端。
 *
 * 关键约束（F10 §4.1）：
 * - 每次请求带 X-Request-Id；不带 X-Tenant-Id；
 * - 同源 HttpOnly Cookie 由浏览器携带（withCredentials），请求层不读令牌；
 * - validateStatus 一律放行，由信封解析统一解释 HTTP 状态；
 * - 仅 401 + 70300005 触发刷新，刷新单飞，成功后才重放原请求一次。
 */
export function createHttpClient(options: HttpClientOptions = {}): HttpClient {
  const http: AxiosInstance = axios.create({
    baseURL: options.baseURL ?? '',
    timeout: options.timeoutMs ?? 15_000,
    withCredentials: true,
    adapter: options.adapter
  })

  let handlers: SessionHandlers = {
    refreshSession: options.refreshSession,
    onSessionExpired: options.onSessionExpired
  }
  let refreshPromise: Promise<void> | null = null

  const refreshOnce = (): Promise<void> => {
    if (!refreshPromise) {
      const refresh = handlers.refreshSession
      refreshPromise = (refresh ? refresh() : Promise.reject(new Error('no refresh handler')))
        .catch((failure: unknown) => {
          // 同一次刷新单飞只登出一次，避免并发 401 重复触发。
          handlers.onSessionExpired?.()
          throw failure
        })
        .finally(() => {
          refreshPromise = null
        })
    }
    return refreshPromise
  }

  const execute = async <T>(
    method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE',
    url: string,
    payload: { params?: QueryParams; data?: unknown },
    options: RequestOptions,
    refreshed: boolean
  ): Promise<T> => {
    const requestId = createRequestId()
    const headers: Record<string, string> = {
      'X-Request-Id': requestId,
      ...(options.headers ?? {})
    }
    if (method !== 'GET') {
      headers['Content-Type'] = 'application/json; charset=utf-8'
    }
    if (options.idempotencyKey) {
      headers['Idempotency-Key'] = options.idempotencyKey
    }

    let response: AxiosResponse<unknown>
    try {
      response = await http.request<unknown>({
        method,
        url,
        params: payload.params,
        data: payload.data,
        headers,
        signal: options.signal,
        validateStatus: () => true
      })
    } catch (caught) {
      throw networkError(requestId, caught)
    }

    const body = response.data
    if (!isApiEnvelope(body)) {
      throw new ApiError({
        code: 'ENVELOPE',
        message: '响应不是统一信封，请按 request_id 报障',
        httpStatus: response.status,
        retryable: response.status >= 500,
        action: response.status >= 500 ? 'RETRY' : 'NONE',
        requestId,
        kind: 'envelope'
      })
    }

    const envelope = body
    if (response.status >= 200 && response.status < 300 && envelope.code === SUCCESS_CODE) {
      return (envelope as ApiEnvelope<T>).data
    }

    const error = new ApiError({
      code: envelope.code,
      message: envelope.message,
      httpStatus: response.status,
      retryable:
        'retryable' in envelope && typeof envelope.retryable === 'boolean'
          ? envelope.retryable
          : false,
      action: 'action' in envelope ? normalizeAction(envelope.action) : undefined,
      requestId: 'request_id' in envelope ? envelope.request_id : requestId,
      traceId: 'trace_id' in envelope ? envelope.trace_id : undefined,
      docUrl: 'doc_url' in envelope ? envelope.doc_url : undefined
    })

    const shouldRefresh =
      !refreshed &&
      response.status === 401 &&
      error.code === CODE_TOKEN_EXPIRED &&
      !isAuthPath(url) &&
      typeof handlers.refreshSession === 'function'

    if (shouldRefresh) {
      try {
        await refreshOnce()
        return await execute<T>(method, url, payload, options, true)
      } catch {
        // 刷新失败时必须抛出原业务错误，保留原始 code/request_id。
        // 登出回调已在 refreshOnce 的单飞链路内触发一次。
        throw error
      }
    }

    if (response.status === 401 && error.code === CODE_TOKEN_EXPIRED && !isAuthPath(url)) {
      handlers.onSessionExpired?.()
    }
    throw error
  }

  return {
    get: <T>(url: string, params?: QueryParams, requestOptions: RequestOptions = {}) =>
      execute<T>('GET', url, { params }, requestOptions, false),
    post: <T>(url: string, body?: unknown, requestOptions: RequestOptions = {}) =>
      execute<T>('POST', url, { data: body }, requestOptions, false),
    put: <T>(url: string, body?: unknown, requestOptions: RequestOptions = {}) =>
      execute<T>('PUT', url, { data: body }, requestOptions, false),
    patch: <T>(url: string, body?: unknown, requestOptions: RequestOptions = {}) =>
      execute<T>('PATCH', url, { data: body }, requestOptions, false),
    delete: <T>(url: string, requestOptions: RequestOptions = {}) =>
      execute<T>('DELETE', url, {}, requestOptions, false),
    getPage: async <T>(
      url: string,
      query: QueryParams = {},
      requestOptions: RequestOptions = {}
    ) => {
      const page = clampPage(Number(query['page']))
      const pageSize = clampPageSize(Number(query['page_size']))
      const data = await execute<unknown>(
        'GET',
        url,
        { params: { ...query, page, page_size: pageSize } },
        requestOptions,
        false
      )
      if (
        !isRecord(data) ||
        !Array.isArray(data['list']) ||
        typeof data['total'] !== 'number' ||
        typeof data['has_more'] !== 'boolean'
      ) {
        throw new ApiError({
          code: 'ENVELOPE',
          message: '分页响应结构不正确',
          kind: 'envelope'
        })
      }
      return data as unknown as PageResult<T>
    },
    setSessionHandlers: (next: SessionHandlers) => {
      handlers = { ...handlers, ...next }
    },
    download: async (
      url: string,
      params: QueryParams = {},
      requestOptions: RequestOptions = {}
    ) => {
      const requestId = createRequestId()
      let response: AxiosResponse<Blob>
      try {
        response = await http.request<Blob>({
          method: 'GET',
          url,
          params,
          responseType: 'blob',
          headers: { 'X-Request-Id': requestId, ...(requestOptions.headers ?? {}) },
          signal: requestOptions.signal,
          validateStatus: () => true
        })
      } catch (caught) {
        throw networkError(requestId, caught)
      }
      if (response.status >= 200 && response.status < 300) {
        return response.data
      }
      // 错误响应此时是 Blob；能读出信封就沿用它的 message/code。
      let message = '下载失败，请按 request_id 报障'
      let code = 'DOWNLOAD'
      try {
        const text = await response.data.text()
        const parsed: unknown = JSON.parse(text)
        if (isRecord(parsed)) {
          if (typeof parsed['message'] === 'string') message = parsed['message']
          if (typeof parsed['code'] === 'string' || typeof parsed['code'] === 'number') {
            code = String(parsed['code'])
          }
        }
      } catch {
        // 非 JSON 错误体：保留通用提示。
      }
      throw new ApiError({
        code,
        message,
        httpStatus: response.status,
        retryable: response.status >= 500,
        action: response.status >= 500 ? 'RETRY' : 'NONE',
        requestId
      })
    }
  }
}
