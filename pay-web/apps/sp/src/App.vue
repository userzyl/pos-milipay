<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ConfigProvider from 'antdv-next/dist/config-provider/index'
import { ConsoleLayout, buildAntdTheme, useResolvedTheme } from '@pos-web/ui'
import { appConfig } from './app-config'
import { session } from '@/stores/instance'

const auth = session().auth
const route = useRoute()
const router = useRouter()

/** 登录/403/404 不套布局壳；业务路由在会话未就绪时也不渲染菜单。 */
const isBare = computed(() => route.meta.layout === 'bare' || auth.identity === null)

/* 组件库主题跟随 <html data-theme>，与 CSS 令牌同源（见 @pos-web/ui/antd-theme）。 */
const resolvedTheme = useResolvedTheme()
const antdTheme = computed(() => buildAntdTheme(resolvedTheme.value, 'sp'))
const menus = computed(() => auth.visibleMenus(appConfig.menu))

async function onNavigate(path: string): Promise<void> {
  await router.push(path)
}

async function onLogout(): Promise<void> {
  await auth.logout()
  await router.replace(appConfig.loginPath ?? '/partner/login')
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
