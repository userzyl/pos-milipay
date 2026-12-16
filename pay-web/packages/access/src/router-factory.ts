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
  /**
   * 覆盖 `config.routes`（V7 手写路由树用）。
   *
   * 为什么不直接把手写路由塞进 `config.routes`：`app-config.ts` 的 `routes`
   * 仍由 `createPageRoutes()` 提供（未拆分模块继续用），两者是"替换"而非"追加"关系。
   * 传 `routes` 即表示端已经接管路由装配；不传则沿用 config（向后兼容）。
   */
  readonly routes?: readonly ConsoleRouteConfig[]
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

/**
 * 合并「端手写路由」与「注册表生成路由」，**手写优先**。
 *
 * 为什么必须去重：V7 重构把部分模块拆成独立页面后，手写路由与注册表生成的路由
 * 会指向同一个 path（如 `P-OP-11` 在注册表里有一条，拆出的 `govern/act-as` 也有一条）。
 * 两条同 path 的路由同时注册时，vue-router 只保留**先注册**的那条匹配，
 * 而注册表的组件是旧的聚合页 —— 结果就是手写路由被静默覆盖、页面渲染成旧版甚至 404。
 *
 * 策略：以 path 为键，手写路由先入表并标记占位，注册表只补未出现的 path。
 * 这样"端接管了哪些页面"完全由端自己决定，注册表退化为兜底。
 */
function mergeRoutes(
  handwritten: readonly ConsoleRouteConfig[] | undefined,
  generated: readonly ConsoleRouteConfig[]
): readonly ConsoleRouteConfig[] {
  if (!handwritten || handwritten.length === 0) return generated
  const taken = new Set(handwritten.map((route) => route.path))
  return [...handwritten, ...generated.filter((route) => !taken.has(route.path))]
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
    ...mergeRoutes(options.routes, options.config.routes).map(toRouteRecord),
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
