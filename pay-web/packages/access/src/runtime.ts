import type { Pinia } from 'pinia'
import type { ConsoleEntry } from '@pos-web/shared'
import { createHttpClient, type HttpClient, type HttpClientOptions } from '@pos-web/request'
import { createAuthStore, type AuthStoreApi } from './auth-store'

export interface SessionRuntime {
  readonly http: HttpClient
  readonly auth: AuthStoreApi
}

export interface SessionRuntimeOptions {
  readonly entry: ConsoleEntry
  readonly pinia: Pinia
  /** 可注入已创建的客户端；不传则按默认配置创建。 */
  readonly http?: HttpClient
  readonly httpOptions?: HttpClientOptions
}

/**
 * 会话装配器（F10 §4.3）。
 *
 * 顺序：HTTP 客户端 → auth store → 把刷新/过期回调注册回客户端。
 * 两个回调是闭包，创建客户端时不解引用 store，避免循环依赖。
 */
export function createSessionRuntime(options: SessionRuntimeOptions): SessionRuntime {
  const http = options.http ?? createHttpClient(options.httpOptions)
  const auth = createAuthStore(options.pinia, { entry: options.entry, http })
  http.setSessionHandlers({
    refreshSession: () => auth.refresh(),
    onSessionExpired: () => auth.expire()
  })
  return { http, auth }
}
