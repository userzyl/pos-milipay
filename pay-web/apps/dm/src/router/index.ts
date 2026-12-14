import { createConsoleRouter } from '@pos-web/access'
import { ForbiddenView, NotFoundView, WorkbenchView } from '@pos-web/ui'
import { appConfig } from '@/app-config'
import { session } from '@/stores/instance'
import LoginPage from '@/views/LoginPage.vue'

/**
 * 端内路由装配（F10 §2.2、§4.3）。
 *
 * 只调用 `createConsoleRouter`；守卫、菜单、登录跳转统一在 access 内实现。
 * P3-05 页面注册表冻结后，页面路由从 `app-config.routes` 注入。
 */
export function createAppRouter() {
  return createConsoleRouter({
    config: appConfig,
    auth: session().auth,
    components: {
      login: LoginPage,
      workbench: WorkbenchView,
      forbidden: ForbiddenView,
      notFound: NotFoundView
    }
  })
}
