import type { RouteLocationNormalized, RouteLocationRaw } from 'vue-router'
import type { DataScope } from '@pos-web/shared'
import type { AuthStoreApi } from './auth-store'
import { canAccessDataScope } from './permission'

declare module 'vue-router' {
  interface RouteMeta {
    /** 公共页（登录、错误页）不需要会话。 */
    requiresAuth?: boolean
    permission?: string
    permissions?: readonly string[]
    dataScopes?: readonly DataScope[]
    /** 写操作路由：只读模式下一律拒绝。 */
    write?: boolean
    /** 页面布局：`bare` 表示不套控制台布局壳（登录/错误页）。 */
    layout?: 'console' | 'bare'
    /** 编译期页面注册表主键；P3-05 起每条业务路由必须带。 */
    pageId?: string
    title?: string
  }
}

export interface AuthGuardOptions {
  readonly auth: AuthStoreApi
  readonly loginPath?: string
  readonly forbiddenRouteName?: string
  readonly errorRouteName?: string
}

function metaPermissions(to: RouteLocationNormalized): readonly string[] {
  const fromArray = Array.isArray(to.meta.permissions) ? to.meta.permissions : []
  const single = typeof to.meta.permission === 'string' ? [to.meta.permission] : []
  return [...single, ...fromArray]
}

function metaDataScopes(to: RouteLocationNormalized): readonly DataScope[] {
  return Array.isArray(to.meta.dataScopes) ? to.meta.dataScopes : []
}

/**
 * 路由守卫（F10 §7、F11 §4.4）。
 *
 * - 未认证 → 登录页并带 redirect；
 * - 无权限 / 数据域不符 → 404 同形（不暴露资源存在性）；
 * - 只读模式 → 写路由拒绝；
 * - 菜单与守卫共用同一个 permission checker（来自 auth store）。
 */
/** 异步守卫：结构上可直接赋给 `router.beforeEach`。 */
export type AuthGuard = (to: RouteLocationNormalized) => Promise<boolean | RouteLocationRaw>

export function createAuthGuard(options: AuthGuardOptions): AuthGuard {
  const loginPath = options.loginPath ?? '/login'
  const forbidden = { name: options.forbiddenRouteName ?? 'not-found' } as RouteLocationRaw
  const failure = { name: options.errorRouteName ?? 'error' } as RouteLocationRaw

  return async (to): Promise<boolean | RouteLocationRaw> => {
    if (to.path === loginPath || to.meta.requiresAuth === false) {
      return true
    }

    try {
      const identity = await options.auth.ensureSession()
      if (!identity) {
        return { path: loginPath, query: { redirect: to.fullPath } }
      }
    } catch {
      return failure
    }

    const permissions = metaPermissions(to)
    if (permissions.length > 0 && !options.auth.canAny(permissions)) {
      return forbidden
    }

    const scopes = metaDataScopes(to)
    if (scopes.length > 0 && !canAccessDataScope(options.auth.dataScope, scopes)) {
      return forbidden
    }

    if (options.auth.readonly && to.meta.write === true) {
      return forbidden
    }

    return true
  }
}
