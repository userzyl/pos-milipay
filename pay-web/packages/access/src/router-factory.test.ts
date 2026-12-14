import { describe, expect, it, vi } from 'vitest'
import { createPinia } from 'pinia'
import { createMemoryHistory } from 'vue-router'
import { defineComponent, h } from 'vue'
import type { HttpClient } from '@pos-web/request'
import { createAuthStore } from './auth-store'
import type { ConsoleAppConfig, ConsoleRouteConfig } from './app-config'
import type { MeData } from './identity'
import { createConsoleRouter } from './router-factory'

const Stub = defineComponent({ render: () => h('div') })

function meData(permissions: string[]): MeData {
  return {
    account: { id: 'acc_1', name: '张三' },
    tenant: 't_1',
    roles: ['ADMIN'],
    permissions,
    data_scope: 'MERCHANT',
    entry: 'MCH',
    readonly: false
  }
}

function fakeHttp(get: () => Promise<MeData>): HttpClient {
  return {
    get: vi.fn(get),
    post: vi.fn(async () => ({})),
    put: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
    getPage: vi.fn(),
    setSessionHandlers: vi.fn()
  } as unknown as HttpClient
}

const config: ConsoleAppConfig = {
  appId: 'mch',
  entry: 'MCH',
  dataScope: 'MERCHANT',
  title: 'POS-MiliPay 商户',
  base: '/mch/',
  loginPath: '/login',
  menu: [],
  routes: [
    {
      path: '/mch/trades',
      name: 'trades',
      component: Stub,
      meta: { permission: 'trade.order.read' }
    }
  ]
}

function makeRouter(get: () => Promise<MeData>, extraRoutes?: ConsoleRouteConfig[]) {
  const auth = createAuthStore(createPinia(), { entry: 'MCH', http: fakeHttp(get) })
  return createConsoleRouter({
    config,
    auth,
    history: createMemoryHistory(),
    ...(extraRoutes ? { extraRoutes } : {}),
    components: {
      login: Stub,
      workbench: Stub,
      forbidden: Stub,
      notFound: Stub
    }
  })
}

describe('createConsoleRouter', () => {
  it('未登录访问业务页跳登录并带 redirect', async () => {
    const router = makeRouter(async () => {
      throw { httpStatus: 401, code: '70300004' }
    })
    await router.push('/mch/trades')
    expect(router.currentRoute.value.name).toBe('login')
    expect(router.currentRoute.value.query.redirect).toBe('/mch/trades')
  })

  it('已登录且权限命中时进入业务页', async () => {
    const router = makeRouter(async () => meData(['trade.order.read']))
    await router.push('/mch/trades')
    expect(router.currentRoute.value.name).toBe('trades')
  })

  it('权限不足与未知路径统一 404 同形', async () => {
    const denied = makeRouter(async () => meData([]))
    await denied.push('/mch/trades')
    expect(denied.currentRoute.value.name).toBe('not-found')

    const missing = makeRouter(async () => meData(['trade.order.read']))
    await missing.push('/mch/not-exist')
    expect(missing.currentRoute.value.name).toBe('not-found')
  })

  it('会话装配异常落到 404，不导航到未注册路由', async () => {
    const router = makeRouter(async () => {
      throw new Error('session load failed')
    })
    await router.push('/mch/trades')
    expect(router.currentRoute.value.name).toBe('not-found')
  })

  it('登录页不要求会话', async () => {
    const router = makeRouter(async () => {
      throw new Error('不应调用 /me')
    })
    await router.push('/login')
    expect(router.currentRoute.value.name).toBe('login')
  })

  /**
   * `extraRoutes`：注册表之外的公共页（服务商自助注册用）。
   *
   * 两条都必须成立，否则"自助注册"要么登不进去、要么绕过权限：
   * - `requiresAuth: false` → 未登录直接可访问，且**不调用 /me**；
   * - 带 `permission` 的额外路由仍走权限判定 → 无权限落 404 同形。
   */
  it('extraRoutes 里的公共页未登录可访问，且不触发会话请求', async () => {
    const router = makeRouter(
      async () => {
        throw new Error('公共页不应调用 /me')
      },
      [
        {
          path: '/mch/register',
          name: 'register',
          component: Stub,
          meta: { requiresAuth: false, layout: 'bare' }
        }
      ]
    )
    await router.push('/mch/register')
    expect(router.currentRoute.value.name).toBe('register')
  })

  it('extraRoutes 里带 permission 的路由仍受权限约束', async () => {
    const extra: ConsoleRouteConfig[] = [
      {
        path: '/mch/extra',
        name: 'extra',
        component: Stub,
        meta: { permission: 'trade.order.read' }
      }
    ]
    const denied = makeRouter(async () => meData([]), extra)
    await denied.push('/mch/extra')
    expect(denied.currentRoute.value.name).toBe('not-found')

    const allowed = makeRouter(async () => meData(['trade.order.read']), extra)
    await allowed.push('/mch/extra')
    expect(allowed.currentRoute.value.name).toBe('extra')
  })
})
