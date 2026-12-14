<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ConfigProvider from 'antdv-next/dist/config-provider/index'
import { ConsoleLayout, PayFlowDoc, buildAntdTheme, useResolvedTheme } from '@pos-web/ui'
import { loadServerMenus, type ConsoleMenuSection, type ServerMenuNode } from '@pos-web/access'
import { appConfig } from './app-config'
import { flowDocOf } from './flow/op-flows'
import { http } from './api/instance'
import { session } from '@/stores/instance'

const auth = session().auth
const route = useRoute()
const router = useRouter()

/** 登录/403/404 不套布局壳；业务路由在会话未就绪时也不渲染菜单。 */
const isBare = computed(() => route.meta.layout === 'bare' || auth.identity === null)

/* 组件库主题跟随 <html data-theme>，与 CSS 令牌同源（见 @pos-web/ui/antd-theme）。 */
const resolvedTheme = useResolvedTheme()
const antdTheme = computed(() => buildAntdTheme(resolvedTheme.value, 'op'))

/**
 * 菜单来源：服务端有效菜单优先，静态注册表兜底（§18.1 / §18.2#3）。
 *
 * 首次渲染同步使用静态菜单，避免"等服务端返回才出菜单"造成布局跳动；
 * 服务端返回后替换。请求失败/未登录/空树时 loadServerMenus 返回静态菜单，
 * 不会让菜单加载失败导致白屏。
 */
const serverMenu = ref<readonly ConsoleMenuSection[] | null>(null)
const baseMenu = computed(() => serverMenu.value ?? appConfig.menu)
const menus = computed(() => auth.visibleMenus(baseMenu.value))

let menuRequest = 0
async function reloadMenus(): Promise<void> {
  const requestId = ++menuRequest
  serverMenu.value = null
  if (!auth.identity) return
  const loaded = await loadServerMenus(
    () => http.get<ServerMenuNode[]>('/v1/auth/menus'),
    appConfig.menu
  )
  // 会话在请求期间变化（登录/登出/切换账号）时丢弃旧结果。
  if (requestId === menuRequest) {
    serverMenu.value = loaded === appConfig.menu ? null : loaded
  }
}

watch(
  () => auth.identity,
  () => void reloadMenus(),
  { immediate: true }
)

/**
 * 当前页的业务流程图。
 *
 * 放在 layout 层统一注入，而不是每个页面各引一次：
 * 35 个功能页逐个手写必然出现措辞漂移（同一个"号源"有的页面叫通道、
 * 有的叫线路），而且新增页面时容易被忘掉。集中一处，改一次全站生效。
 *
 * 没配置的功能页返回 null，不渲染说明条——宁可没有，也不要放一张错的图。
 */
const flowDoc = computed(() => flowDocOf(route.path))

async function onNavigate(path: string): Promise<void> {
  await router.push(path)
}

async function onLogout(): Promise<void> {
  await auth.logout()
  await router.replace(appConfig.loginPath ?? '/admin/login')
}
</script>

<template>
  <ConfigProvider :theme="antdTheme">
    <router-view v-if="isBare" v-slot="{ Component }">
      <Transition name="fade-slide" mode="out-in" appear>
        <div class="route-stage">
          <component :is="Component" />
        </div>
      </Transition>
    </router-view>
    <ConsoleLayout
      v-else
      :title="appConfig.title"
      :menus="menus"
      :active-path="route.path"
      :user-name="auth.identity?.accountName ?? ''"
      :readonly="auth.readonly"
      @navigate="onNavigate"
      @logout="onLogout"
    >
      <PayFlowDoc v-if="flowDoc" :doc="flowDoc" />
      <router-view v-slot="{ Component }">
        <Transition name="fade-slide" mode="out-in" appear>
          <div class="route-stage">
            <component :is="Component" />
          </div>
        </Transition>
      </router-view>
    </ConsoleLayout>
  </ConfigProvider>
</template>
