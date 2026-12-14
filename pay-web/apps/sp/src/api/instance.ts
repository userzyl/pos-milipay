import type { HttpClient, PageResult, QueryParams, RequestOptions } from '@pos-web/request'
import { session } from '../stores/instance'

/**
 * 端内 HTTP 实例门面（F10 §2.2、§7 第 4 步）。
 *
 * 页面只 import 这里的 `http`；URL 仍必须在 `api/*.ts` 中声明。
 * 门面延迟到调用时取运行时，避免模块加载顺序造成 undefined。
 */
export const http: HttpClient = {
  get<T>(url: string, params?: QueryParams, options?: RequestOptions): Promise<T> {
    return session().http.get<T>(url, params, options)
  },
  post<T>(url: string, body?: unknown, options?: RequestOptions): Promise<T> {
    return session().http.post<T>(url, body, options)
  },
  put<T>(url: string, body?: unknown, options?: RequestOptions): Promise<T> {
    return session().http.put<T>(url, body, options)
  },
  patch<T>(url: string, body?: unknown, options?: RequestOptions): Promise<T> {
    return session().http.patch<T>(url, body, options)
  },
  delete<T>(url: string, options?: RequestOptions): Promise<T> {
    return session().http.delete<T>(url, options)
  },
  getPage<T>(url: string, query?: QueryParams, options?: RequestOptions): Promise<PageResult<T>> {
    return session().http.getPage<T>(url, query, options)
  },
  download(url: string, params?: QueryParams, options?: RequestOptions): Promise<Blob> {
    return session().http.download(url, params, options)
  },
  setSessionHandlers(handlers): void {
    session().http.setSessionHandlers(handlers)
  }
}
