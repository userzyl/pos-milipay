/**
 * @pos-web/access 唯一出口。
 *
 * 约束：不 import 任何 UI 组件；组件（登录页、布局壳、工作台）由端注入。
 * 会话只按 `/v1/account/me` 与 401 错误码判定，前端不解析 JWT、不读 Cookie。
 */

export type { ConsoleIdentity, LoginData, MeAccount, MeData } from './identity'
export { isConsoleEntry, isDataScope, mapLogin, mapMe } from './identity'
export { canAccessDataScope, createPermissionChecker } from './permission'
export type { PermissionChecker } from './permission'
export { visibleMenuSections, serverMenuSections, loadServerMenus } from './menu'
export type {
  ConsoleMenuItem,
  ConsoleMenuSection,
  ServerMenuFetcher,
  ServerMenuNode,
  VisibleMenuItem,
  VisibleMenuSection
} from './menu'
export { createAuthStore } from './auth-store'
export type { AuthStoreApi, AuthStoreOptions, LoginPayload, SessionStatus, ForgotSendPayload,
  ForgotSendResult, ForgotConfirmPayload, ForgotConfirmResult } from './auth-store'
export { createAuthGuard } from './route-guard'
export type { AuthGuard, AuthGuardOptions } from './route-guard'
export { createSessionRuntime } from './runtime'
export type { SessionRuntime, SessionRuntimeOptions } from './runtime'
export type { ConsoleAppConfig, ConsoleAppId, ConsoleRouteConfig } from './app-config'
export { createConsoleRouter } from './router-factory'
export type { ConsoleRouterComponents, ConsoleRouterOptions } from './router-factory'
export { PAGE_REGISTRY, PAGE_REGISTRY_BY_ID, createPageRoutes, pagesForEnd } from './page-registry'
export { useList, usePagedList } from './list-state'
export type { ListState, ListStatus, PagedListOptions, PagedListState } from './list-state'
export { useExportTask } from './export-task'
export type {
  ExportTaskApi,
  ExportTaskItemView,
  ExportTaskOptions,
  ExportTaskRow
} from './export-task'
export type { PageApiDependency, PageEnd, PageId, PageRegistryEntry } from './page-registry'
