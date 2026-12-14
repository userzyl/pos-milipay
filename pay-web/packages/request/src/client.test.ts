import { describe, expect, it, vi } from 'vitest'
import type { AxiosAdapter, AxiosResponse, InternalAxiosRequestConfig } from 'axios'
import { createHttpClient } from './client'
import { ApiError } from './api-error'

interface HeaderCarrier {
  get?: (name: string) => unknown
  [key: string]: unknown
}

function headerValue(config: InternalAxiosRequestConfig, name: string): string | undefined {
  const headers = config.headers as unknown as HeaderCarrier
  if (typeof headers?.get === 'function') {
    const value = headers.get(name)
    return typeof value === 'string' ? value : undefined
  }
  const value = headers?.[name]
  return typeof value === 'string' ? value : undefined
}

function respond(
  config: InternalAxiosRequestConfig,
  status: number,
  data: unknown
): AxiosResponse<unknown> {
  return {
    data,
    status,
    statusText: '',
    headers: {},
    config
  }
}

function envelope<T>(data: T, code = '0', message = 'OK') {
  return { code, message, request_id: 'req_server', data, trace_id: 'tr_server' }
}

function errorEnvelope(code: string, message: string, action = 'NONE') {
  return {
    code,
    message,
    request_id: 'req_error',
    trace_id: 'tr_error',
    retryable: false,
    action,
    doc_url: `https://docs/errors/${code}`
  }
}

describe('http client', () => {
  it('解包成功信封，带 X-Request-Id 且不注入令牌/租户头', async () => {
    let captured: InternalAxiosRequestConfig | undefined
    const adapter: AxiosAdapter = async (config) => {
      captured = config
      return respond(config, 200, envelope({ ok: true }))
    }
    const client = createHttpClient({ adapter })
    await expect(client.get<{ ok: boolean }>('/v1/demo')).resolves.toEqual({ ok: true })

    expect(captured?.withCredentials).toBe(true)
    expect(headerValue(captured!, 'X-Request-Id')).toMatch(/^req_/)
    expect(headerValue(captured!, 'X-Tenant-Id')).toBeUndefined()
    expect(headerValue(captured!, 'Authorization')).toBeUndefined()
  })

  it('分页 page_size 收敛到 1–100，返回 {list,total,has_more}', async () => {
    const sizes: number[] = []
    const adapter: AxiosAdapter = async (config) => {
      sizes.push(Number(config.params?.page_size))
      return respond(config, 200, envelope({ list: [], total: 0, has_more: false }))
    }
    const client = createHttpClient({ adapter })
    await client.getPage('/v1/demo', { page_size: 500 })
    await client.getPage('/v1/demo', { page_size: 0, page: 0 })
    expect(sizes).toEqual([100, 1])
  })

  it('G5：分页响应缺 list/total/has_more 时按 ENVELOPE 报错，不静默兜底', async () => {
    const adapter: AxiosAdapter = async (config) =>
      respond(config, 200, envelope({ list: [], total: 0 }))
    const client = createHttpClient({ adapter })
    const error = await client.getPage('/v1/demo').catch((caught: unknown) => caught)
    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).code).toBe('ENVELOPE')
    expect((error as ApiError).message).toContain('分页响应结构不正确')
  })

  it('G4：信封 action 只保留五值枚举，未知值/缺省都降级 NONE', async () => {
    const failWith = (action?: string) => ({
      code: '70300001',
      message: '拒绝',
      request_id: 'req_error',
      trace_id: 'tr_error',
      retryable: false,
      ...(action === undefined ? {} : { action })
    })
    const adapter: AxiosAdapter = async (config) => {
      const url = config.url ?? ''
      const action = url.endsWith('/retry')
        ? 'RETRY'
        : url.endsWith('/unknown')
          ? 'DROP_TABLE'
          : undefined
      return respond(config, 400, failWith(action))
    }
    const client = createHttpClient({ adapter })

    const retry = await client.get('/v1/retry').catch((caught: unknown) => caught)
    expect((retry as ApiError).action).toBe('RETRY')

    const unknown = await client.get('/v1/unknown').catch((caught: unknown) => caught)
    expect((unknown as ApiError).action).toBe('NONE')

    const missing = await client.get('/v1/missing').catch((caught: unknown) => caught)
    expect((missing as ApiError).action).toBe('NONE')
  })

  it('403 / 横向同形 404 都归为权限类型，且不携带业务数据', async () => {
    const adapter: AxiosAdapter = async (config) => {
      const url = config.url ?? ''
      if (url.endsWith('/forbidden')) {
        return respond(config, 403, errorEnvelope('70300001', '无该功能权限'))
      }
      return respond(config, 404, errorEnvelope('70300002', '资源不存在或无权访问'))
    }
    const client = createHttpClient({ adapter })

    const forbidden = await client.get('/v1/forbidden').catch((error: unknown) => error)
    expect(forbidden).toBeInstanceOf(ApiError)
    expect((forbidden as ApiError).isPermissionError).toBe(true)
    expect((forbidden as ApiError).isHidden).toBe(false)

    const missing = await client.get('/v1/missing').catch((error: unknown) => error)
    expect((missing as ApiError).isPermissionError).toBe(true)
    expect((missing as ApiError).isHidden).toBe(true)
  })

  it('非信封响应按 ENVELOPE 报错', async () => {
    const adapter: AxiosAdapter = async (config) => respond(config, 200, '<html>gateway</html>')
    const client = createHttpClient({ adapter })
    const error = await client.get('/v1/demo').catch((caught: unknown) => caught)
    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).code).toBe('ENVELOPE')
  })

  it('并发 401 只刷新一次，并在刷新成功后重放原请求', async () => {
    let refreshed = false
    let refreshCount = 0
    const keys: Array<string | undefined> = []
    const adapter: AxiosAdapter = async (config) => {
      keys.push(headerValue(config, 'Idempotency-Key'))
      if (!refreshed) {
        return respond(config, 401, errorEnvelope('70300005', '令牌已失效'))
      }
      return respond(config, 200, envelope({ url: config.url }))
    }
    const client = createHttpClient({
      adapter,
      refreshSession: async () => {
        refreshCount += 1
        await Promise.resolve()
        refreshed = true
      }
    })

    const [first, second] = await Promise.all([
      client.post('/v1/orders', {}, { idempotencyKey: 'idem-1' }),
      client.post('/v1/orders', {}, { idempotencyKey: 'idem-1' })
    ])
    expect(refreshCount).toBe(1)
    expect(first).toEqual({ url: '/v1/orders' })
    expect(second).toEqual({ url: '/v1/orders' })
    expect(keys).toHaveLength(4)
    expect(new Set(keys)).toEqual(new Set(['idem-1']))
  })

  it('刷新失败统一登出并抛出原业务错误', async () => {
    const onSessionExpired = vi.fn()
    const adapter: AxiosAdapter = async (config) =>
      respond(config, 401, errorEnvelope('70300005', '令牌已失效'))
    const client = createHttpClient({
      adapter,
      refreshSession: async () => {
        throw new Error('refresh failed')
      },
      onSessionExpired
    })

    const error = await client.get('/v1/demo').catch((caught: unknown) => caught)
    expect(onSessionExpired).toHaveBeenCalledTimes(1)
    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).code).toBe('70300005')
    expect((error as ApiError).httpStatus).toBe(401)
  })

  it('并发刷新失败只登出一次', async () => {
    const onSessionExpired = vi.fn()
    let refreshCount = 0
    const adapter: AxiosAdapter = async (config) =>
      respond(config, 401, errorEnvelope('70300005', '令牌已失效'))
    const client = createHttpClient({
      adapter,
      refreshSession: async () => {
        refreshCount += 1
        await Promise.resolve()
        throw new Error('refresh failed')
      },
      onSessionExpired
    })

    const results = await Promise.all([
      client.get('/v1/a').catch((error: unknown) => error),
      client.get('/v1/b').catch((error: unknown) => error)
    ])
    expect(refreshCount).toBe(1)
    expect(onSessionExpired).toHaveBeenCalledTimes(1)
    expect(results.map((item) => (item as ApiError).code)).toEqual(['70300005', '70300005'])
  })

  it('登出/刷新路径 401 不触发刷新单飞', async () => {
    let refreshCount = 0
    const adapter: AxiosAdapter = async (config) =>
      respond(config, 401, errorEnvelope('70300005', '令牌已失效'))
    const client = createHttpClient({
      adapter,
      refreshSession: async () => {
        refreshCount += 1
      }
    })
    await client.post('/v1/auth/logout', {}).catch(() => undefined)
    await client.post('/v1/auth/refresh', {}).catch(() => undefined)
    expect(refreshCount).toBe(0)
  })

  it('登录/刷新路径不触发刷新单飞', async () => {
    let refreshCount = 0
    const adapter: AxiosAdapter = async (config) =>
      respond(config, 401, errorEnvelope('70300005', '令牌已失效'))
    const client = createHttpClient({
      adapter,
      refreshSession: async () => {
        refreshCount += 1
      }
    })
    await client.post('/v1/auth/login', {}).catch(() => undefined)
    expect(refreshCount).toBe(0)
  })

  it('网络异常归一为可重试 ApiError', async () => {
    const adapter: AxiosAdapter = async () => {
      throw new Error('socket hang up')
    }
    const client = createHttpClient({ adapter })
    const error = await client.get('/v1/demo').catch((caught: unknown) => caught)
    expect((error as ApiError).code).toBe('NETWORK')
    expect((error as ApiError).retryable).toBe(true)
    expect((error as ApiError).requestId).toMatch(/^req_/)
  })
})
