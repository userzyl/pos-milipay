import type { AxiosAdapter, AxiosRequestConfig, AxiosResponse } from 'axios'
import { clampPage, clampPageSize } from '@pos-web/shared'

/**
 * 开发期 fixtures 适配器（F15 G1–G6 的落地手段）。
 *
 * 背景：本地/CI 的后端在数据库查询路径上不稳定时，页面连"能不能渲染"都无法验收。
 * 本适配器把请求在**传输层**截获并返回**真实信封结构**，页面与 `api/*.ts` 零改动；
 * 关掉 `VITE_USE_FIXTURES` 即回到真实网络。
 *
 * 边界（必须守住）：
 * - 只依赖 axios 类型，不认识任何业务字段；
 * - 不写业务计算：金额、状态、分润一律由调用方（fixtures 数据文件）用 `@pos-web/shared` 的纯函数产出；
 * - 不产出 UI 副作用，不弹提示；
 * - 生产构建不引入：由端侧 `import.meta.env` 判断后再装配。
 */

/** 信封成功码（02/12 §2.3）。 */
const SUCCESS_CODE = '0'

export interface FixtureRequest {
  readonly method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  /** 路径参数已解析进 `params`，此处为模板路径（如 `/v1/admin/sp/:sp_no`）。 */
  readonly path: string
  readonly pathParams: Readonly<Record<string, string>>
  readonly query: URLSearchParams
  /** 已解析的 JSON 请求体；非 JSON 时为 `null`。 */
  readonly body: unknown
}

/** 处理结果：直接给 `data`，或给完整信封的 `code`/`message` 用于模拟失败。 */
export type FixtureResult =
  | { readonly data: unknown }
  | { readonly code: string; readonly message: string; readonly httpStatus?: number }

export type FixtureHandler = (request: FixtureRequest) => FixtureResult | Promise<FixtureResult>

export interface FixtureRoute {
  readonly method: FixtureRequest['method']
  readonly path: string
  readonly handler: FixtureHandler
}

export interface FixtureAdapterOptions {
  readonly routes: readonly FixtureRoute[]
  /** 模拟网络延迟（毫秒），默认 60；给 0 可让单测同步完成。 */
  readonly delayMs?: number
  /** 未命中路由时的兜底：默认返回 404 信封，便于立刻发现漏配。 */
  readonly onMiss?: (request: FixtureRequest) => FixtureResult
}

/** 匹配结果：命中的路由 + 解析出的路径参数。 */
interface MatchResult {
  readonly route: FixtureRoute
  readonly pathParams: Record<string, string>
}

const PARAM_PATTERN = /\{([^}]+)\}/g

/** 把 `/v1/xxx/{id}` 归一化为 `:id` 形式，并提取同名参数。 */
function matchPath(template: string, actual: string): Record<string, string> | null {
  const names: string[] = []
  const source = template.replace(PARAM_PATTERN, (_full, name: string) => {
    names.push(name)
    return '([^/]+)'
  })
  const regex = new RegExp(`^${source}$`)
  const result = regex.exec(actual)
  if (!result) return null
  const params: Record<string, string> = {}
  names.forEach((name, index) => {
    params[name] = decodeURIComponent(result[index + 1] ?? '')
  })
  return params
}

function normalizePath(url: string): string {
  const withoutQuery = url.split('?')[0] ?? url
  // 允许调用方带 baseURL 前缀；只保留 /v1 之后的部分做匹配。
  const index = withoutQuery.indexOf('/v1/')
  return index >= 0 ? withoutQuery.slice(index) : withoutQuery
}

function parseBody(data: unknown): unknown {
  if (typeof data !== 'string') return data ?? null
  try {
    return JSON.parse(data) as unknown
  } catch {
    return null
  }
}

function buildResponse(
  config: AxiosRequestConfig,
  status: number,
  payload: unknown,
  requestId: string
): AxiosResponse<unknown> {
  return {
    data: payload,
    status,
    statusText: status === 200 ? 'OK' : 'Error',
    headers: { 'x-request-id': requestId, 'content-type': 'application/json' },
    config: config as AxiosResponse['config']
  }
}

/**
 * 创建 fixtures 适配器。
 *
 * 注意：`validateStatus: () => true` 由 `createHttpClient` 统一设置，本适配器
 * 只负责"把状态码与信封如实产出"，不替业务层判断成功与否。
 */
export function createFixtureAdapter(options: FixtureAdapterOptions): AxiosAdapter {
  const delayMs = options.delayMs ?? 60
  let sequence = 0

  return async (config: AxiosRequestConfig): Promise<AxiosResponse<unknown>> => {
    const method = (config.method ?? 'get').toUpperCase() as FixtureRequest['method']
    const path = normalizePath(config.url ?? '')
    const query = new URLSearchParams()

    // 后端多个端点是「POST + query 参数」（如 job 的 disable/enable/copy、
    // approval 的 decide）。HttpClient 没有给 post 留 params 位，前端按真实契约
    // 把 query 直接写进 URL，fixtures 必须如实读到，否则 handler 拿不到参数、
    // 页面会误判成「后端没实现」。URL 内联 query 优先于 config.params。
    const urlText = config.url ?? ''
    const mark = urlText.indexOf('?')
    if (mark >= 0) {
      const inline = new URLSearchParams(urlText.slice(mark + 1))
      for (const [key, value] of inline) query.set(key, value)
    }
    const rawParams = config.params as Record<string, unknown> | undefined
    if (rawParams) {
      for (const [key, value] of Object.entries(rawParams)) {
        if (value === undefined || value === null || query.has(key)) continue
        query.set(key, String(value))
      }
    }

    let matched: MatchResult | null = null
    for (const route of options.routes) {
      if (route.method !== method) continue
      const pathParams = matchPath(route.path, path)
      if (pathParams) {
        matched = { route, pathParams }
        break
      }
    }

    const request: FixtureRequest = {
      method,
      path: matched?.route.path ?? path,
      pathParams: matched?.pathParams ?? {},
      query,
      body: parseBody(config.data)
    }

    sequence += 1
    const requestId = `req_fixture_${sequence}_${Date.now().toString(36)}`

    if (delayMs > 0) {
      await new Promise((resolve) => setTimeout(resolve, delayMs))
    }

    const result = matched
      ? await matched.route.handler(request)
      : (options.onMiss?.(request) ?? {
          code: 'MOCK_NOT_FOUND',
          message: `fixtures 未配置 ${method} ${path}`,
          httpStatus: 404
        })

    if ('data' in result) {
      return buildResponse(
        config,
        200,
        {
          code: SUCCESS_CODE,
          message: 'OK',
          request_id: requestId,
          data: result.data,
          trace_id: `tr_${requestId.slice(4)}`
        },
        requestId
      )
    }

    const status = result.httpStatus ?? 400
    return buildResponse(
      config,
      status,
      {
        code: result.code,
        message: result.message,
        request_id: requestId,
        retryable: status >= 500,
        action: status >= 500 ? 'RETRY' : 'NONE',
        trace_id: `tr_${requestId.slice(4)}`
      },
      requestId
    )
  }
}

/** 分页信封：`{ list, total, has_more }`（F15 G5）。收敛规则复用 shared，避免两处不一致。 */
export function pageOf<T>(
  rows: readonly T[],
  query: URLSearchParams
): { list: T[]; total: number; has_more: boolean } {
  const page = clampPage(Number(query.get('page') ?? undefined))
  const size = clampPageSize(Number(query.get('page_size') ?? undefined))
  const start = (page - 1) * size
  const slice = rows.slice(start, start + size)
  return { list: slice, total: rows.length, has_more: start + slice.length < rows.length }
}

/** 按关键字做大小写不敏感的包含匹配；空关键字视为不筛选。 */
export function matchKeyword(keyword: string | null, ...fields: readonly (string | null)[]): boolean {
  if (!keyword) return true
  const needle = keyword.trim().toLowerCase()
  if (!needle) return true
  return fields.some((field) => (field ?? '').toLowerCase().includes(needle))
}

/** 按枚举筛选；空值视为不筛选。 */
export function matchEnum(value: string | null, actual: string | null): boolean {
  if (!value) return true
  return value === (actual ?? '')
}
