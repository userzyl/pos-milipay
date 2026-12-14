import { createConsoleRouter } from '@pos-web/access'
import { ForbiddenView, NotFoundView } from '@pos-web/ui'
import { appConfig } from '@/app-config'
import { session } from '@/stores/instance'
import LoginPage from '@/views/LoginPage.vue'
import WorkbenchHomeView from '@/views/WorkbenchHomeView.vue'
import SpOnboardView from '@/views/merchant/SpOnboardView.vue'

/**
 * 端内路由装配（F10 §2.2、§4.3）。
 *
 * 只调用 `createConsoleRouter`；守卫、菜单、登录跳转统一在 access 内实现。
 * P3-05 页面注册表冻结后，页面路由从 `app-config.routes` 注入。
 *
 * 工作台用 `components.workbench` 注入（不是加一条 routes 条目）：
 * `createConsoleRouter` 把 `config.base` 单点映射到 `workbench` 路由，
 * 若另建一条 `/admin/` 路由会与它撞路径、且绕过守卫的统一装配顺序。
 *
 * **服务商入驻页走 `extraRoutes`**：它是 P-OP-02 的写操作补全，尚无独立注册表编号
 * （注册表已冻结 80 页，新增条目会打破 `page-registry.test.ts` 的计数断言）。
 * `extraRoutes` 同样过权限守卫（meta 里带 permission），因此不存在"绕过鉴权"。
 */
export function createAppRouter() {
  return createConsoleRouter({
    config: appConfig,
    auth: session().auth,
    extraRoutes: [
      {
        path: '/admin/sp/onboard',
        name: 'sp-onboard',
        component: SpOnboardView,
        meta: {
          requiresAuth: true,
          permission: 'sp.profile.create',
          title: '服务商入驻'
        }
      }
    ],
    components: {
      login: LoginPage,
      workbench: WorkbenchHomeView,
      forbidden: ForbiddenView,
      notFound: NotFoundView
    }
  })
}
