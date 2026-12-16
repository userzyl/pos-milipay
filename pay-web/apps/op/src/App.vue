<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ConfigProvider from 'antdv-next/dist/config-provider/index'
import { ConsoleLayout, PayFlowDoc, buildAntdTheme, useResolvedTheme } from '@pos-web/ui'
import type { CommandResult } from '@pos-web/ui'
import {
  backLabel,
  backTarget,
  createTabStore,
  isPageLevelPath,
  loadServerMenus,
  querySignature,
  readOrigin,
  resolvePageTitle,
  type ConsoleMenuSection,
  type VisibleMenuItem,
  type VisibleMenuSection,
  type ServerMenuNode
} from '@pos-web/access'
import { appConfig } from './app-config'
import { flowDocOf } from './flow/op-flows'
import { http } from './api/instance'
import { fetchWorkbench } from './api/workbench'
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

/**
 * 导航待处置红点。
 *
 * 数据来自工作台聚合（`/v1/admin/workbench` 的 `todos`）：
 * 每条 todo 带 `path` 与 `count`，按 path 挂到对应菜单项上。
 *
 * 为什么在 App.vue 做注入而不是改菜单配置：
 * 待办数是**运行时数据**，菜单配置是静态的。把待办写进菜单配置会让
 * "改菜单"和"刷新待办"耦合在一起，还得为它单开一个写入通道。
 *
 * 只给有权限的 todo 计数：`todos` 本身已按权限过滤（后端裁剪），
 * 前端这里再按 path 匹配即可（path 找不到对应菜单项就忽略，不报错）。
 */
const todoByPath = ref<ReadonlyMap<string, number>>(new Map())

/**
 * 把待办数挂到菜单项上（返回新对象，不改原菜单树）。
 * 递归到叶子：只有当项 path 命中 todo 的 path 才给 badge。
 */
function withBadges(
  sections: readonly VisibleMenuSection[],
  todo: ReadonlyMap<string, number>
): readonly VisibleMenuSection[] {
  const decorate = (items: readonly VisibleMenuItem[]): readonly VisibleMenuItem[] =>
    items.map((item) => {
      const own = item.path ? todo.get(item.path) : undefined
      const children = item.children ? decorate(item.children) : undefined
      return {
        ...item,
        ...(own && own > 0 ? { badge: own } : {}),
        ...(children ? { children } : {})
      }
    })
  return sections.map((section) => ({ ...section, items: decorate(section.items) }))
}

const menusWithBadges = computed(() =>
  todoByPath.value.size === 0 ? menus.value : withBadges(menus.value, todoByPath.value)
)

async function loadTodos(): Promise<void> {
  if (!auth.identity) return
  try {
    const data = await fetchWorkbench()
    const map = new Map<string, number>()
    for (const todo of data.todos ?? []) {
      if (!todo.path || !todo.count) continue
      map.set(todo.path, (map.get(todo.path) ?? 0) + todo.count)
    }
    todoByPath.value = map
  } catch {
    /* 待办是增强信息：拉不到就不显示红点，不影响导航 */
  }
}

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
  () => {
    void reloadMenus()
    void loadTodos()
  },
  { immediate: true }
)

/**
 * 当前页的业务流程图。
 *
 * 放在 layout 层统一注入，而不是每个页面各引一次：35 个功能页逐个手写必然出现
 * 措辞漂移（同一个"号源"有的页面叫通道、有的叫线路），而且新增页面时容易被忘掉。
 * 集中一处，改一次全站生效。没配置的功能页返回 null，不渲染说明条。
 */
const flowDoc = computed(() => flowDocOf(route.path))

/* ── 多页签（规范 §5.7） ────────────────────────────────────── */
const tabStore = createTabStore({ end: 'op', homePath: appConfig.base, homeTitle: '首页' })
tabStore.hydrate()

const tabs = computed(() => tabStore.tabs.value)
const activeTab = computed(() => tabStore.active.value)

function flattenQuery(): Record<string, string> {
  const flat: Record<string, string> = {}
  for (const [key, value] of Object.entries(route.query)) {
    if (typeof value === 'string') flat[key] = value
  }
  return flat
}

/**
 * 路由变化 → 维护页签。
 *
 * 只对「页面级叶子」生效：`?tab=` 子入口、详情抽屉、筛选与分页都不产生新页签
 * （否则一个页面能刷出 20 个页签）。页签身份是 path（不含 query）。
 */
watch(
  () => [route.path, route.query] as const,
  ([path]) => {
    if (isBare.value) return
    if (!isPageLevelPath(menus.value, path)) return
    const title = resolvePageTitle(menus.value, path, String(route.meta.title ?? ''))
    tabStore.open(path, title, flattenQuery())
  },
  { immediate: true }
)

/** 页面内筛选/页签变化时把视图状态写回当前页签（刷新后能还原）。 */
watch(
  () => querySignature(route.query),
  () => {
    if (isBare.value) return
    tabStore.syncQuery(route.path, flattenQuery())
  }
)

function onSelectTab(path: string): void {
  const tab = tabs.value.find((item) => item.path === path)
  const query = tab ? { ...tab.query } : {}
  void router.push({ path, query })
}

function onCloseTab(path: string): void {
  const wasActive = tabStore.active.value === path
  const next = tabStore.close(path)
  if (wasActive && next) void router.push(next)
}

function onCloseOtherTabs(path: string): void {
  tabStore.closeOthers(path)
  void router.push(path)
}

function onCloseRightTabs(path: string): void {
  tabStore.closeRight(path)
  void router.push(path)
}

/* ── 返回语义（规范 §5.4） ──────────────────────────────────── */
const origin = computed(() => readOrigin(route))
const backText = computed(() => backLabel(origin.value))

function onBack(): void {
  void router.push(backTarget(origin.value, appConfig.base))
}

/* ── 命令面板：业务对象检索（商户号 / 订单号） ───────────────── */
async function searchObjects(keyword: string): Promise<readonly CommandResult[]> {
  const q = keyword.trim()
  if (q.length < 2) return []
  const out: CommandResult[] = []
  try {
    const merchants = await http.get<readonly { mch_no?: string; mch_name?: string }[]>(
      '/v1/admin/mch/list',
      { keyword: q, limit: 5 }
    )
    for (const item of merchants ?? []) {
      if (!item.mch_no) continue
      out.push({
        key: `mch:${item.mch_no}`,
        label: item.mch_name ? `${item.mch_no} · ${item.mch_name}` : item.mch_no,
        hint: '间连商户',
        path: `/admin/mch?keyword=${encodeURIComponent(item.mch_no)}`
      })
    }
  } catch {
    /* 单号检索失败不影响页面检索：静默降级为只搜页面 */
  }
  return out.slice(0, 5)
}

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
      :menus="menusWithBadges"
      :active-path="route.path"
      :active-query="route.query"
      :user-name="auth.identity?.accountName ?? ''"
      :readonly="auth.readonly"
      :tabs="tabs"
      :active-tab="activeTab ?? ''"
      :crumb-title="String(route.meta.title ?? '')"
      :back-label="backText"
      :command-search="searchObjects"
      @navigate="onNavigate"
      @logout="onLogout"
      @back="onBack"
      @select-tab="onSelectTab"
      @close-tab="onCloseTab"
      @close-other-tabs="onCloseOtherTabs"
      @close-right-tabs="onCloseRightTabs"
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
