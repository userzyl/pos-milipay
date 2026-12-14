import type { Component } from 'vue'
import type { RouteMeta, RouteRecordRaw } from 'vue-router'
import type { ConsoleEntry, DataScope } from '@pos-web/shared'
import type { ConsoleMenuSection } from './menu'

export type ConsoleAppId = 'op' | 'sp' | 'mch' | 'dm'

/** 端内业务路由声明；页面组件由端注入，不在 access 内引用 UI。 */
export interface ConsoleRouteConfig {
  readonly path: string
  readonly name: string
  readonly component: Component
  readonly meta?: RouteMeta
  readonly props?: RouteRecordRaw['props']
}

/**
 * 四端唯一差异点（F10 §1.3）。
 *
 * `entry` 只是登录入口声明，不构成权限；数据域以 `/me` 返回为准。
 * `menu` 与 `routes` 由端配置；权限码在 P3-05 按实际注册表冻结。
 */
export interface ConsoleAppConfig {
  readonly appId: ConsoleAppId
  readonly entry: ConsoleEntry
  readonly dataScope: DataScope
  readonly title: string
  readonly base: string
  readonly loginPath?: string
  readonly menu: readonly ConsoleMenuSection[]
  readonly routes: readonly ConsoleRouteConfig[]
}
