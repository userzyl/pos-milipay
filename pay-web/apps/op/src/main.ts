import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'antdv-next/dist/reset.css'
import '@pos-web/ui/styles/global.css'
import { createSessionRuntime } from '@pos-web/access'
import App from './App.vue'
import { appConfig } from './app-config'
import { buildFixtureAdapter } from './api/fixtures/runtime'
import { opFixtureRoutes } from './api/fixtures/routes'
import { createAppRouter } from './router'
import { registerSession } from './stores/instance'

/**
 * 装配顺序（F10 §4.3，不可调换）：
 * createApp → Pinia → createSessionRuntime（http + auth，回调闭包延迟求值）
 * → 路由（守卫依赖已注册的 auth）→ mount。
 *
 * fixtures 适配器只注入到传输层；`buildFixtureAdapter` 在生产构建恒为 `undefined`，
 * 因此线上不会出现假数据（见 api/fixtures/runtime.ts）。
 */
const app = createApp(App)
const pinia = createPinia()

/**
 * 视觉身份：`data-end` 决定强调色相/密度档/版心宽度（见 docs/design/视觉设计系统-20261208.md §2.3）。
 * `index.html` 的内联脚本已按同一值预置（防首屏闪色），这里以 `appConfig.appId`
 * 再写一次作为权威值：两处同源同值，幂等，只有配置改名时才需要同步改 html。
 */
document.documentElement.dataset.end = appConfig.appId

app.use(pinia)
registerSession(
  createSessionRuntime({
    entry: appConfig.entry,
    pinia,
    httpOptions: { adapter: buildFixtureAdapter(opFixtureRoutes) }
  })
)

const router = createAppRouter()
app.use(router)

app.mount('#app')
