import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import type { RouteLocationNormalized } from 'vue-router'
import type { HttpClient } from '@pos-web/request'
import { createAuthStore } from './auth-store'
import type { LoginData, MeData } from './identity'
import { canAccessDataScope, createPermissionChecker } from './permission'
import { visibleMenuSections, type ConsoleMenuSection } from './menu'
import { createAuthGuard } from './route-guard'

function meData(overrides: Partial<MeData> = {}): MeData {
  return {
    account: { id: 'acc_1', name: '张三' },
    tenant: 't_1',
    roles: ['ADMIN'],
    permissions: ['trade.order.read', 'finance.settlement.read'],
    data_scope: 'MERCHANT',
    entry: 'MCH',
    readonly: false,
    ...overrides
  }
}

function loginData(overrides: Partial<LoginData> = {}): LoginData {
  return {
    account_id: 'acc_1',
    tenant_id: 't_1',
    tenant_code: 'demo',
    entry: 'MCH',
    roles: ['ADMIN'],
    permissions: ['trade.order.read'],
    data_scope: 'MERCHANT',
    readonly: false,
    pwd_must_change: false,
    ...overrides
  }
}

function fakeHttp(
  get: () => Promise<MeData>,
  post: (url?: string, body?: unknown) => Promise<unknown> = async () => ({})
) {
  const http = {
    get: vi.fn(get),
    post: vi.fn(post),
    setSessionHandlers: vi.fn()
  }
  return http as unknown as HttpClient & {
    get: ReturnType<typeof vi.fn>
    post: ReturnType<typeof vi.fn>
  }
}

function route(meta: Record<string, unknown>, fullPath = '/mch/trades'): RouteLocationNormalized {
  return {
    path: fullPath,
    fullPath,
    meta
  } as unknown as RouteLocationNormalized
}

describe('permission & data scope', () => {
  it('空权限列表拒绝一切；数据域精确匹配', () => {
    const empty = createPermissionChecker([])
    expect(empty.can('trade.order.read')).toBe(false)
    expect(empty.canAny([])).toBe(false)
    expect(empty.canAll([])).toBe(false)

    expect(canAccessDataScope('MERCHANT', ['MERCHANT'])).toBe(true)
    expect(canAccessDataScope('MERCHANT', ['PLATFORM'])).toBe(false)
    expect(canAccessDataScope(null, ['PLATFORM'])).toBe(false)
    expect(canAccessDataScope('PLATFORM', [])).toBe(false)
  })
})

describe('menu', () => {
  it('无权限项不出现；ready:false 保留并禁用；数据域精确过滤', () => {
    const sections: ConsoleMenuSection[] = [
      {
        key: 'trade',
        label: '交易',
        items: [
          { key: 'orders', label: '交易查询', permission: 'trade.order.read', path: '/mch/trades' },
          { key: 'refund', label: '退款', permission: 'trade.refund.create', path: '/mch/refunds' },
          { key: 'help', label: '帮助', path: '/mch/help', ready: false },
          { key: 'platform', label: '平台配置', path: '/admin', dataScopes: ['PLATFORM'] }
        ]
      },
      {
        key: 'empty',
        label: '空分组',
        items: [{ key: 'none', label: '无', permission: 'not.exist.code' }]
      }
    ]
    const result = visibleMenuSections(
      sections,
      createPermissionChecker(['trade.order.read']),
      'MERCHANT'
    )
    expect(result).toHaveLength(1)
    expect(result[0]?.items.map((item) => item.key)).toEqual(['orders', 'help'])
    expect(result[0]?.items[1]).toMatchObject({ disabled: true, statusText: '即将开放' })
  })

  it('ready:false 不绕过权限裁剪，也不产生可点击项（不出现点击报错）', () => {
    const sections: ConsoleMenuSection[] = [
      {
        key: 'finance',
        label: '财务',
        items: [
          // 明确规划但后端未落地：disabled + 即将开放，必须有权限才可见。
          { key: 'recon', label: '对账', permission: 'finance.recon.read', path: '/mch/recon', ready: false },
          // 无权限：即便 ready:true 也不出现（H4 只做减法）。
          { key: 'adjust', label: '调账', permission: 'finance.adjust.create', path: '/mch/adjust', ready: true }
        ]
      }
    ]
    const checker = createPermissionChecker(['finance.recon.read'])
    const result = visibleMenuSections(sections, checker, 'MERCHANT')

    expect(result).toHaveLength(1)
    const items = result[0]?.items ?? []
    expect(items.map((item) => item.key)).toEqual(['recon'])
    expect(items[0]).toMatchObject({
      disabled: true,
      statusText: '即将开放',
      permission: 'finance.recon.read'
    })
    // 无权限项被裁掉，不因 ready:true 而泄漏。
    expect(items.some((item) => item.key === 'adjust')).toBe(false)
  })
})

describe('auth store', () => {
  beforeEach(() => setActivePinia(createPinia()))

  it('/me 装配身份，并发 ensureSession 只请求一次', async () => {
    const http = fakeHttp(async () => meData())
    const auth = createAuthStore(createPinia(), { entry: 'MCH', http })
    const [a, b] = await Promise.all([auth.ensureSession(), auth.ensureSession()])
    expect(http.get).toHaveBeenCalledTimes(1)
    expect(a?.accountName).toBe('张三')
    expect(b?.dataScope).toBe('MERCHANT')
    expect(auth.can('trade.order.read')).toBe(true)
    expect(auth.status).toBe('authenticated')
  })

  it('401 归为匿名；未知数据域进入 error', async () => {
    const unauthorized = fakeHttp(async () => {
      throw { httpStatus: 401, code: '70300004' }
    })
    const anonymous = createAuthStore(createPinia(), { entry: 'MCH', http: unauthorized })
    await expect(anonymous.ensureSession()).resolves.toBeNull()
    expect(anonymous.status).toBe('anonymous')

    const badScope = fakeHttp(async () => meData({ data_scope: 'ROOT' }))
    const failed = createAuthStore(createPinia(), { entry: 'MCH', http: badScope })
    await expect(failed.ensureSession()).rejects.toThrow('未知数据域')
    expect(failed.status).toBe('error')
  })

  it('refresh 更新身份，logout 即使失败也清理', async () => {
    const http = fakeHttp(
      async () => meData(),
      async (url: unknown) => {
        if (url === '/v1/auth/refresh') return loginData()
        throw new Error('logout failed')
      }
    )
    const auth = createAuthStore(createPinia(), { entry: 'MCH', http })
    await auth.refresh()
    expect(auth.status).toBe('authenticated')
    expect(auth.can('trade.order.read')).toBe(true)

    await auth.logout()
    expect(auth.status).toBe('anonymous')
    expect(auth.identity).toBeNull()
  })

  it('login 携带 entry/回填改密标记；refresh 的 tenant_code=null 也能装配', async () => {
    const http = fakeHttp(
      async () => meData(),
      async (url: unknown) => {
        if (url === '/v1/auth/login') return loginData({ pwd_must_change: true })
        if (url === '/v1/auth/refresh') return loginData({ tenant_code: null })
        return {}
      }
    )
    const auth = createAuthStore(createPinia(), { entry: 'MCH', http })
    await auth.login({ tenant_code: 'demo', account: 'u_1', password: 'p' })
    expect(http.post.mock.calls[0]?.[1]).toMatchObject({ entry: 'MCH', tenant_code: 'demo' })
    expect(auth.pwdMustChange).toBe(true)

    await auth.refresh()
    expect(auth.status).toBe('authenticated')
    expect(auth.identity?.tenantId).toBe('t_1')
  })

  it('过期提示只消费一次', () => {
    const http = fakeHttp(async () => meData())
    const auth = createAuthStore(createPinia(), { entry: 'MCH', http })
    auth.expire()
    expect(auth.consumeExpiredNotice()).toBe(true)
    expect(auth.consumeExpiredNotice()).toBe(false)
  })
})

describe('route guard', () => {
  beforeEach(() => setActivePinia(createPinia()))

  it('未认证跳登录并带 redirect', async () => {
    const http = fakeHttp(async () => {
      throw { httpStatus: 401, code: '70300004' }
    })
    const auth = createAuthStore(createPinia(), { entry: 'MCH', http })
    const guard = createAuthGuard({ auth })
    await expect(guard(route({}))).resolves.toEqual({
      path: '/login',
      query: { redirect: '/mch/trades' }
    })
  })

  it('权限不足与只读写操作都返回 404 同形', async () => {
    const http = fakeHttp(async () => meData({ readonly: true }))
    const auth = createAuthStore(createPinia(), { entry: 'MCH', http })
    const guard = createAuthGuard({ auth, forbiddenRouteName: 'not-found' })

    await expect(guard(route({ permissions: ['trade.refund.create'] }))).resolves.toEqual({
      name: 'not-found'
    })

    await expect(guard(route({ write: true }))).resolves.toEqual({ name: 'not-found' })
  })

  it('数据域不符拒绝，命中则放行', async () => {
    const http = fakeHttp(async () => meData())
    const auth = createAuthStore(createPinia(), { entry: 'MCH', http })
    const guard = createAuthGuard({ auth })

    await expect(guard(route({ dataScopes: ['PLATFORM'] }))).resolves.toEqual({ name: 'not-found' })

    await expect(
      guard(route({ dataScopes: ['MERCHANT'], permission: 'trade.order.read' }))
    ).resolves.toBe(true)
  })
})
