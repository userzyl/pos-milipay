import type { Component } from 'vue'
import {
  createRouter,
  createWebHistory,
  type RouteLocationNormalized,
  type RouteRecordRaw,
  type Router,
  type RouterHistory
} from 'vue-router'
import type { ConsoleAppConfig, ConsoleRouteConfig } from './app-config'
import type { AuthStoreApi } from './auth-store'
import { createAuthGuard } from './route-guard'

export interface ConsoleRouterComponents {
  readonly login: Component
  readonly workbench: Component
  readonly forbidden: Component
  readonly notFound: Component
}

export interface ConsoleRouterOptions {
  readonly config: ConsoleAppConfig
  readonly auth: AuthStoreApi
  readonly components: ConsoleRouterComponents
  /**
   * 注册表之外的附加路由（公共页）。
   *
   * 为什么需要：页面注册表 `createPageRoutes` 生成的路由一律 `requiresAuth: true`，
   * 而「服务商自助注册」这类页面**必须在未登录状态可用**（需求 §5.1.1 第①步）。
   * 把 `requiresAuth: false` 塞进注册表会破坏"每条业务路由都需鉴权"的机检断言，
   * 因此走这条显式通道，由端自己声明公共页。
   */
  readonly extraRoutes?: readonly ConsoleRouteConfig[]
  /** 仅单测注入 memory history；生产固定 createWebHistory（F10 §2.4.1）。 */
  readonly history?: RouterHistory
  readonly loginPath?: string
  readonly forbiddenPath?: string
}

function toRouteRecord(route: ConsoleRouteConfig): RouteRecordRaw {
  return {
    path: route.path,
    name: route.name,
    component: route.component,
    meta: route.meta,
    props: route.props
  }
}

function errorProps(route: RouteLocationNormalized): { requestId: string } {
  return {
    requestId: typeof route.query.request_id === 'string' ? route.query.request_id : ''
  }
}

/**
 * 四端路由工厂（F10 §4.3、§7）。
 *
 * 装配顺序：路由表 → 守卫 → 端路由；守卫与菜单共用同一个 auth store 的 checker。
 * 登录页、403、404 使用 `layout: 'bare'`，不套控制台布局壳。
 */
export function createConsoleRouter(options: ConsoleRouterOptions): Router {
  const loginPath = options.loginPath ?? options.config.loginPath ?? `${options.config.base}login`
  const forbiddenPath = options.forbiddenPath ?? '/403'

  const routes: RouteRecordRaw[] = [
    {
      path: loginPath,
      name: 'login',
      component: options.components.login,
      meta: { requiresAuth: false, layout: 'bare' }
    },
    {
      path: options.config.base,
      name: 'workbench',
      component: options.components.workbench,
      props: { title: options.config.title },
      meta: {}
    },
    ...options.config.routes.map(toRouteRecord),
    ...(options.extraRoutes ?? []).map(toRouteRecord),
    {
      path: forbiddenPath,
      name: 'forbidden',
      component: options.components.forbidden,
      props: errorProps,
      meta: { requiresAuth: false, layout: 'bare' }
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: options.components.notFound,
      props: errorProps,
      meta: { requiresAuth: false, layout: 'bare' }
    }
  ]

  const router = createRouter({
    // 路由表路径自带端前缀（/admin/...），history 不再重复加 base；Vite base 只负责资源前缀。
    history: options.history ?? createWebHistory(),
    routes
  })

  router.beforeEach(
    createAuthGuard({
      auth: options.auth,
      loginPath,
      // 权限不足与资源不存在统一走 404 同形（F10 §10.3）。
      forbiddenRouteName: 'not-found',
      // 会话装配异常同样落到 404，避免导航到未注册的 error 路由。
      errorRouteName: 'not-found'
    })
  )

  return router
}
