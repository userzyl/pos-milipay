import { createConsoleRouter } from '@pos-web/access'
import { ForbiddenView, NotFoundView, WorkbenchView } from '@pos-web/ui'
import { appConfig } from '@/app-config'
import { session } from '@/stores/instance'
import LoginPage from '@/views/LoginPage.vue'
import PartnerRegisterView from '@/views/PartnerRegisterView.vue'
import PartnerTrialView from '@/views/PartnerTrialView.vue'

/**
 * 端内路由装配（F10 §2.2、§4.3）。
 *
 * 只调用 `createConsoleRouter`；守卫、菜单、登录跳转统一在 access 内实现。
 * P3-05 页面注册表冻结后，页面路由从 `app-config.routes` 注入。
 *
 * 两条路由走 `extraRoutes`：
 * - `/partner/register`：**未登录**可用（需求 §5.1.1 第①步就是自助注册），
 *   而注册表生成的路由一律 `requiresAuth: true`；因此与登录页同为 `layout: 'bare'`。
 * - `/partner/trial`：试用与转正，注册表已冻结 16 页（新增条目会打破计数断言），
 *   故在此声明，且 meta 带 `permission` 走同一条守卫，不存在绕过鉴权。
 */
export function createAppRouter() {
  return createConsoleRouter({
    config: appConfig,
    auth: session().auth,
    extraRoutes: [
      {
        path: '/partner/trial',
        name: 'partner-trial',
        component: PartnerTrialView,
        meta: { requiresAuth: true, permission: 'sp.trial.read', title: '试用与转正' }
      },
      {
        path: '/partner/register',
        name: 'partner-register',
        component: PartnerRegisterView,
        meta: { requiresAuth: false, layout: 'bare', title: '服务商自助开通' }
      }
    ],
    components: {
      login: LoginPage,
      workbench: WorkbenchView,
      forbidden: ForbiddenView,
      notFound: NotFoundView
    }
  })
}
