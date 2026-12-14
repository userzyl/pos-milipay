<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { Component } from 'vue'
import type { VisibleMenuItem, VisibleMenuSection } from '@pos-web/access'
import { motion } from 'motion-v'
import {
  AccountBookOutlined,
  ApiOutlined,
  AppstoreOutlined,
  BulbFilled,
  BulbOutlined,
  ClockCircleOutlined,
  CrownOutlined,
  DatabaseOutlined,
  DownOutlined,
  ExportOutlined,
  FileTextOutlined,
  HomeOutlined,
  LogoutOutlined,
  MenuFoldOutlined,
  MenuOutlined,
  MenuUnfoldOutlined,
  SafetyCertificateOutlined,
  SearchOutlined,
  SettingOutlined,
  ShopOutlined,
  SwapOutlined,
  TeamOutlined,
  ThunderboltOutlined
} from '@ant-design/icons-vue'
import MenuNode from './MenuNode.vue'
import {
  DEFAULT_THEME_PREFERENCE,
  THEME_LABEL,
  applyTheme,
  readThemePreference,
  resolveTheme,
  setThemePreference,
  watchSystemTheme,
  type ResolvedTheme,
  type ThemePreference
} from '../theme'

/**
 * 四端共用布局壳（F10 §1.2、§2.1）。
 *
 * 菜单已由 access 按权限与数据域裁剪；本组件只渲染，不重新判定权限。
 * 无权限项不会到达这里，`ready:false` 项显示"即将开放"且不可点击。
 *
 * 视觉 V6「Enterprise Indigo」：
 *   - 实底侧栏 + 1px 分隔线 + 顶栏玻璃；层级靠留白与阴影，不靠发光；
 *   - 侧栏三级菜单，≥1200px 展开/图标两态，768–1199px 自动图标态，
 *     <768px 变抽屉（汉堡按钮 + 遮罩）；
 *   - 顶栏三段：面包屑 / 命令面板（⌘K）/ 主题 + 用户菜单。
 * 端身份由 `<html data-end>` 决定（各端 main.ts 一行），本组件不参与判定。
 */
const props = withDefaults(
  defineProps<{
    title: string
    menus: readonly VisibleMenuSection[]
    activePath?: string
    userName?: string
    readonly?: boolean
    /** 关闭主题切换按钮（如收银台等不应有偏好的场景）。 */
    hideThemeToggle?: boolean
    /** 顶栏搜索框占位文案；传空串则不渲染搜索入口。 */
    searchPlaceholder?: string
  }>(),
  {
    activePath: '',
    userName: '',
    readonly: false,
    hideThemeToggle: false,
    searchPlaceholder: '搜索页面、商户、订单号…'
  }
)

const emit = defineEmits<{
  navigate: [path: string]
  logout: []
}>()

/** 侧栏折叠状态持久化键；改名会让老用户的偏好丢失。 */
const NAV_COLLAPSED_KEY = 'pos-web:nav-collapsed'

const collapsed = ref(false)
const drawerOpen = ref(false)
const isMobile = ref(false)

const iconMode = computed(() => !isMobile.value && collapsed.value)

/** 面包屑：一级分组 / 二级分组 / 页面名；菜单最多 3 级。找不到时退回品牌名。 */
const crumb = computed(() => {
  for (const section of props.menus) {
    const found = findMenuPath(section.items, props.activePath, [])
    if (found) {
      return { section: section.label, page: found.join(' / ') }
    }
  }
  return { section: '', page: props.title }
})

function findMenuPath(
  items: readonly VisibleMenuItem[],
  activePath: string,
  trail: string[]
): string[] | null {
  for (const item of items) {
    if (item.path && item.path === activePath) {
      return [...trail, item.label]
    }
    const nested = findMenuPath(item.children ?? [], activePath, [...trail, item.label])
    if (nested) return nested
  }
  return null
}

/** 展开的二级分组；持久化，并在路由变化时自动展开当前项所在分组。 */
const NAV_EXPANDED_KEY = 'pos-web:nav-expanded'
const expandedKeys = ref<string[]>(readExpanded())

function readExpanded(): string[] {
  try {
    const raw = globalThis.localStorage?.getItem(NAV_EXPANDED_KEY)
    return raw ? (JSON.parse(raw) as string[]) : []
  } catch {
    return []
  }
}

function persistExpanded(keys: string[]): void {
  try {
    globalThis.localStorage?.setItem(NAV_EXPANDED_KEY, JSON.stringify(keys))
  } catch {
    /* 存储不可用时只影响偏好记忆 */
  }
}

function toggleGroup(key: string): void {
  const next = expandedKeys.value.includes(key)
    ? expandedKeys.value.filter((item) => item !== key)
    : [...expandedKeys.value, key]
  expandedKeys.value = next
  persistExpanded(next)
}

/** 图标态点击分组：展开侧栏并确保该分组处于打开状态（不做取反）。 */
function onExpandFromIcon(key: string): void {
  collapsed.value = false
  persistCollapsed(false)
  if (!expandedKeys.value.includes(key)) {
    const next = [...expandedKeys.value, key]
    expandedKeys.value = next
    persistExpanded(next)
  }
}

/** 自动展开 activePath 的所有祖先分组，保证当前页始终可见。 */
function openAncestorsOfActive(): void {
  const keys = new Set(expandedKeys.value)
  for (const section of props.menus) {
    collectAncestors(section.items, props.activePath, keys)
  }
  expandedKeys.value = [...keys]
}

function collectAncestors(
  items: readonly VisibleMenuItem[],
  activePath: string,
  keys: Set<string>
): boolean {
  let hit = false
  for (const item of items) {
    const childHit = collectAncestors(item.children ?? [], activePath, keys)
    if (childHit && (item.children?.length ?? 0) > 0) {
      keys.add(item.key)
      hit = true
    }
    if (item.path && item.path === activePath) hit = true
  }
  return hit
}

watch(
  () => [props.activePath, props.menus] as const,
  () => openAncestorsOfActive(),
  { immediate: true }
)
onMounted(() => openAncestorsOfActive())

const initial = computed(() => props.userName.trim().slice(0, 1).toUpperCase() || '·')

/* ── 菜单图标：按 key 前缀匹配，未知项退回首字标 ───────────── */
const ICONS: Readonly<Record<string, Component>> = {
  home: HomeOutlined,
  channel: AppstoreOutlined,
  'channel-manage': AppstoreOutlined,
  'source-group': ApiOutlined,
  sources: ApiOutlined,
  allocation: SwapOutlined,
  mappings: SwapOutlined,
  credentials: SafetyCertificateOutlined,
  integration: ThunderboltOutlined,
  merchant: ShopOutlined,
  'sp-group': TeamOutlined,
  'mch-group': ShopOutlined,
  sp: TeamOutlined,
  mch: ShopOutlined,
  dm: ShopOutlined,
  qualifications: FileTextOutlined,
  deactivate: ClockCircleOutlined,
  trade: SwapOutlined,
  'trade-group': SwapOutlined,
  orders: SwapOutlined,
  'finance-group': AccountBookOutlined,
  settlements: AccountBookOutlined,
  payouts: AccountBookOutlined,
  recon: DatabaseOutlined,
  invoices: FileTextOutlined,
  adjustments: FileTextOutlined,
  splits: SwapOutlined,
  deposits: SafetyCertificateOutlined,
  profit: AccountBookOutlined,
  rates: AccountBookOutlined,
  'route-group': SwapOutlined,
  route: SwapOutlined,
  'risk-group': SafetyCertificateOutlined,
  risk: SafetyCertificateOutlined,
  saas: CrownOutlined,
  'open-group': ApiOutlined,
  open: ApiOutlined,
  'commerce-group': CrownOutlined,
  plans: CrownOutlined,
  tenants: ShopOutlined,
  bills: FileTextOutlined,
  renewals: ClockCircleOutlined,
  govern: SettingOutlined,
  'gov-org': TeamOutlined,
  'gov-ops': SettingOutlined,
  accounts: TeamOutlined,
  logs: FileTextOutlined,
  exports: ExportOutlined,
  'job-definitions': ClockCircleOutlined
}

function iconOf(key: string): Component | null {
  return ICONS[key] ?? null
}

function onNavigate(path: string): void {
  drawerOpen.value = false
  paletteOpen.value = false
  emit('navigate', path)
}

/* ── 主题：默认深色；用户选择持久化，按钮在深/浅之间切换 ────── */
const preference = ref<ThemePreference>(readThemePreference(DEFAULT_THEME_PREFERENCE))
const resolved = ref<ResolvedTheme>(resolveTheme(preference.value))
const themeLabel = computed(() => {
  const next = resolved.value === 'dark' ? 'light' : 'dark'
  return `外观：${THEME_LABEL[resolved.value]}（点击切到${THEME_LABEL[next]}）`
})

let stopSystemWatch: (() => void) | null = null
const mediaDisposers: Array<() => void> = []

function watchMedia(query: string, apply: (matches: boolean) => void): () => void {
  const media = globalThis.matchMedia?.(query)
  apply(media?.matches === true)
  if (!media) return () => {}
  const handler = (event: MediaQueryListEvent): void => apply(event.matches)
  media.addEventListener?.('change', handler)
  return () => media.removeEventListener?.('change', handler)
}

function readCollapsed(): boolean {
  try {
    return globalThis.localStorage?.getItem(NAV_COLLAPSED_KEY) === '1'
  } catch {
    return false
  }
}

function persistCollapsed(value: boolean): void {
  try {
    globalThis.localStorage?.setItem(NAV_COLLAPSED_KEY, value ? '1' : '0')
  } catch {
    /* 存储不可用时仅本次生效 */
  }
}

function toggleCollapse(): void {
  if (isMobile.value) {
    drawerOpen.value = !drawerOpen.value
    return
  }
  collapsed.value = !collapsed.value
  persistCollapsed(collapsed.value)
}

function toggleTheme(): void {
  const next: ResolvedTheme = resolved.value === 'dark' ? 'light' : 'dark'
  preference.value = next
  resolved.value = setThemePreference(next)
}

/* ── 命令面板：⌘K 打开，键盘上下选择，回车跳转 ───────────────── */
interface CommandItem {
  readonly key: string
  readonly label: string
  readonly trail: string
  readonly path: string
  readonly disabled: boolean
}

const paletteOpen = ref(false)
const paletteQuery = ref('')
const paletteIndex = ref(0)
const paletteInput = ref<HTMLInputElement | null>(null)

const allCommands = computed<readonly CommandItem[]>(() => {
  const out: CommandItem[] = []
  const walk = (items: readonly VisibleMenuItem[], trail: readonly string[]): void => {
    for (const item of items) {
      if (item.path) {
        out.push({
          key: item.key,
          label: item.label,
          trail: trail.join(' / '),
          path: item.path,
          disabled: item.disabled
        })
      }
      if (item.children?.length) {
        walk(item.children, [...trail, item.label])
      }
    }
  }
  for (const section of props.menus) walk(section.items, [section.label])
  return out
})

const paletteResults = computed<readonly CommandItem[]>(() => {
  const q = paletteQuery.value.trim().toLowerCase()
  const source = allCommands.value.filter((item) => !item.disabled)
  if (!q) return source.slice(0, 8)
  return source
    .filter((item) => `${item.trail} ${item.label} ${item.path}`.toLowerCase().includes(q))
    .slice(0, 8)
})

watch(paletteResults, () => {
  paletteIndex.value = 0
})

async function openPalette(): Promise<void> {
  paletteOpen.value = true
  paletteQuery.value = ''
  paletteIndex.value = 0
  await nextTick()
  paletteInput.value?.focus()
}

function closePalette(): void {
  paletteOpen.value = false
}

function onPaletteKeydown(event: KeyboardEvent): void {
  const total = paletteResults.value.length
  if (event.key === 'ArrowDown') {
    event.preventDefault()
    paletteIndex.value = total === 0 ? 0 : (paletteIndex.value + 1) % total
  } else if (event.key === 'ArrowUp') {
    event.preventDefault()
    paletteIndex.value = total === 0 ? 0 : (paletteIndex.value - 1 + total) % total
  } else if (event.key === 'Enter') {
    event.preventDefault()
    const target = paletteResults.value[paletteIndex.value]
    if (target) onNavigate(target.path)
  } else if (event.key === 'Escape') {
    event.preventDefault()
    closePalette()
  }
}

function onGlobalKeydown(event: KeyboardEvent): void {
  const meta = event.metaKey || event.ctrlKey
  if (meta && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    if (paletteOpen.value) closePalette()
    else void openPalette()
    return
  }
  if (event.key === 'Escape') {
    if (paletteOpen.value) closePalette()
    if (drawerOpen.value) drawerOpen.value = false
  }
}

onMounted(() => {
  collapsed.value = readCollapsed()
  preference.value = readThemePreference(DEFAULT_THEME_PREFERENCE)
  resolved.value = resolveTheme(preference.value)
  applyTheme(resolved.value)

  mediaDisposers.push(
    watchMedia('(max-width: 767px)', (matches) => {
      isMobile.value = matches
      if (!matches) drawerOpen.value = false
    })
  )

  stopSystemWatch = watchSystemTheme((theme) => {
    if (preference.value === 'auto') {
      resolved.value = theme
      applyTheme(theme)
    }
  })

  globalThis.addEventListener?.('keydown', onGlobalKeydown)
})

onBeforeUnmount(() => {
  stopSystemWatch?.()
  stopSystemWatch = null
  for (const dispose of mediaDisposers) dispose()
  mediaDisposers.length = 0
  globalThis.removeEventListener?.('keydown', onGlobalKeydown)
})

/** 窄屏换页后自动收起抽屉与面板，避免遮住新页面。 */
watch(
  () => props.activePath,
  () => {
    drawerOpen.value = false
    paletteOpen.value = false
  }
)
</script>

<template>
  <div
    class="pay-console"
    :class="{
      'is-icon': iconMode,
      'is-mobile': isMobile,
      'is-drawer-open': drawerOpen
    }"
  >
    <a class="pay-console__skip" href="#pay-console-content">跳到主内容</a>

    <div
      v-if="isMobile && drawerOpen"
      class="pay-console__scrim"
      aria-hidden="true"
      @click="drawerOpen = false"
    />

    <aside
      class="pay-console__sider"
      :aria-hidden="isMobile && !drawerOpen ? 'true' : undefined"
      :inert="isMobile && !drawerOpen ? true : undefined"
    >
      <div class="pay-console__brand">
        <span class="pay-console__mark" aria-hidden="true">MP</span>
        <span class="pay-console__brand-text">{{ title }}</span>
        <button
          v-if="!isMobile"
          type="button"
          class="pay-console__collapse"
          :aria-label="collapsed ? '展开导航' : '收起导航'"
          :aria-expanded="!collapsed"
          @click="toggleCollapse"
        >
          <MenuUnfoldOutlined v-if="collapsed" />
          <MenuFoldOutlined v-else />
        </button>
      </div>

      <nav class="pay-console__menu" aria-label="主导航">
        <section v-for="section in menus" :key="section.key" class="pay-console__section">
          <a
            v-if="section.single && section.items[0]?.path"
            class="pay-console__link is-home"
            :class="{ 'is-active': section.items[0].path === activePath }"
            :href="section.items[0].path"
            :aria-current="section.items[0].path === activePath ? 'page' : undefined"
            :title="section.label"
            @click.prevent="onNavigate(section.items[0].path)"
          >
            <span class="pay-console__icon" aria-hidden="true">
              <component :is="iconOf(section.key) ?? HomeOutlined" />
            </span>
            <span class="pay-console__link-label">{{ section.label }}</span>
          </a>
          <h2 v-else class="pay-console__section-title">
            <span>{{ section.label }}</span>
          </h2>
          <ul v-if="!section.single" class="pay-console__items">
            <MenuNode
              v-for="item in section.items"
              :key="item.key"
              :item="item"
              :depth="2"
              :icon-mode="iconMode"
              :icon="iconOf(item.key)"
              :active-path="activePath"
              :expanded-keys="expandedKeys"
              @navigate="onNavigate"
              @toggle="toggleGroup"
              @expand="onExpandFromIcon"
            />
          </ul>
        </section>
      </nav>

      <div class="pay-console__footer">
        <span class="pay-console__pulse" aria-hidden="true" />
        <span class="pay-console__env">生产环境</span>
      </div>
    </aside>

    <div class="pay-console__main">
      <header class="pay-console__header">
        <div class="pay-console__lead">
          <button
            v-if="isMobile"
            type="button"
            class="pay-console__icon-btn"
            aria-label="打开导航菜单"
            :aria-expanded="drawerOpen"
            @click="toggleCollapse"
          >
            <MenuOutlined />
          </button>
          <nav class="pay-console__crumbs" aria-label="面包屑">
            <span v-if="crumb.section && crumb.section !== crumb.page" class="pay-console__crumb-section">{{ crumb.section }}</span>
            <span v-if="crumb.section && crumb.section !== crumb.page" class="pay-console__crumb-sep" aria-hidden="true">/</span>
            <strong class="pay-console__header-title">{{ crumb.page }}</strong>
          </nav>
        </div>

        <div class="pay-console__user">
          <button
            v-if="searchPlaceholder"
            type="button"
            class="pay-console__search"
            :aria-label="`${searchPlaceholder}（快捷键 Ctrl 或 Command 加 K）`"
            @click="openPalette"
          >
            <SearchOutlined class="pay-console__search-icon" aria-hidden="true" />
            <span class="pay-console__search-ph">{{ searchPlaceholder }}</span>
            <kbd class="pay-console__search-kbd" aria-hidden="true">⌘K</kbd>
          </button>

          <button
            v-if="!hideThemeToggle"
            type="button"
            class="pay-console__theme"
            :aria-label="themeLabel"
            :title="themeLabel"
            @click="toggleTheme"
          >
            <BulbFilled v-if="resolved === 'dark'" aria-hidden="true" />
            <BulbOutlined v-else aria-hidden="true" />
          </button>

          <details class="pay-console__usermenu">
            <summary class="pay-console__user-trigger">
              <span class="pay-console__avatar" aria-hidden="true">{{ initial }}</span>
              <span class="pay-console__user-name">{{ userName }}</span>
              <DownOutlined class="pay-console__caret" aria-hidden="true" />
            </summary>
            <div class="pay-console__user-panel">
              <p class="pay-console__user-meta">{{ userName || '未登录' }}</p>
              <p class="pay-console__user-hint">当前会话按数据域裁剪权限</p>
              <button
                type="button"
                class="pay-console__logout"
                data-action="logout"
                @click="emit('logout')"
              >
                <LogoutOutlined aria-hidden="true" />
                退出登录
              </button>
            </div>
          </details>
        </div>
      </header>

      <div v-if="readonly" class="pay-console__readonly">只读浏览：当前会话无写权限</div>

      <main id="pay-console-content" class="pay-console__content">
        <slot />
      </main>
    </div>

    <motion.div
      v-if="paletteOpen"
      class="pay-console__palette-scrim"
      :initial="{ opacity: 0 }"
      :animate="{ opacity: 1 }"
      :transition="{ duration: 0.16 }"
      @click.self="closePalette"
    >
      <motion.div
        class="pay-console__palette"
        role="dialog"
        aria-modal="true"
        aria-label="页面快捷搜索"
        :initial="{ opacity: 0, y: -8, scale: 0.98 }"
        :animate="{ opacity: 1, y: 0, scale: 1 }"
        :transition="{ duration: 0.18, ease: [0.22, 1, 0.36, 1] }"
      >
        <div class="pay-console__palette-search">
          <SearchOutlined aria-hidden="true" />
          <input
            ref="paletteInput"
            v-model="paletteQuery"
            type="search"
            class="pay-console__palette-input"
            placeholder="输入页面名称或路径…"
            autocomplete="off"
            @keydown="onPaletteKeydown"
          />
          <kbd class="pay-console__search-kbd" aria-hidden="true">Esc</kbd>
        </div>
        <ul class="pay-console__palette-list" role="listbox" aria-label="匹配页面">
          <li v-if="paletteResults.length === 0" class="pay-console__palette-empty">
            没有匹配的页面，换个关键词试试
          </li>
          <li v-for="(item, index) in paletteResults" :key="item.key">
            <button
              type="button"
              class="pay-console__palette-item"
              :class="{ 'is-active': index === paletteIndex }"
              role="option"
              :aria-selected="index === paletteIndex"
              @mouseenter="paletteIndex = index"
              @click="onNavigate(item.path)"
            >
              <span class="pay-console__palette-label">{{ item.label }}</span>
              <span class="pay-console__palette-trail">{{ item.trail }}</span>
            </button>
          </li>
        </ul>
      </motion.div>
    </motion.div>
  </div>
</template>

<style scoped>
.pay-console {
  position: relative;
  display: flex;
  height: 100dvh;
  overflow: hidden;
  background: transparent;
}

.pay-console__sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip-path: inset(50%);
  white-space: nowrap;
}

.pay-console__skip {
  position: absolute;
  top: -56px;
  left: var(--space-3);
  z-index: 70;
  padding: var(--space-2) var(--space-3);
  color: var(--on-accent);
  background: var(--accent);
  border-radius: var(--radius-sm);
  text-decoration: none;
  transition: top var(--dur-base) var(--ease-out);
}

.pay-console__skip:focus-visible {
  top: var(--space-3);
}

/* ── 侧栏 ─────────────────────────────────────────────── */
.pay-console__sider {
  position: relative;
  z-index: 20;
  display: flex;
  flex: 0 0 256px;
  flex-direction: column;
  width: 256px;
  overflow: hidden;
  background: var(--nav);
  border-right: 1px solid var(--nav-border);
  transition:
    width var(--dur-base) var(--ease-out),
    flex-basis var(--dur-base) var(--ease-out);
}

.pay-console__brand {
  display: flex;
  gap: 10px;
  align-items: center;
  height: 60px;
  padding: 0 var(--space-4);
  border-bottom: 1px solid var(--nav-border);
}

.pay-console__mark {
  display: inline-flex;
  flex: 0 0 30px;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  color: #fff;
  font-weight: 700;
  font-size: 12px;
  letter-spacing: 0.02em;
  background: var(--brand-gradient);
  border-radius: 8px;
  box-shadow: 0 4px 12px rgb(79 70 229 / 26%);
}

.pay-console__brand-text {
  flex: 1;
  overflow: hidden;
  color: var(--nav-ink-1);
  font-weight: 650;
  font-size: var(--text-label);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pay-console__collapse {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  padding: 0;
  color: var(--nav-ink-3);
  font-size: 14px;
  background: transparent;
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.pay-console__collapse:hover {
  color: var(--nav-ink-1);
  background: var(--nav-2);
}

.pay-console__menu {
  flex: 1;
  padding: var(--space-3) var(--space-2) var(--space-6);
  overflow-y: auto;
}

.pay-console__section + .pay-console__section {
  padding-top: var(--space-2);
  margin-top: var(--space-2);
  border-top: 1px solid var(--nav-border);
}

.pay-console__section-title {
  margin: 0;
  padding: 10px var(--space-3) 6px;
  color: var(--nav-ink-3);
  font-weight: 600;
  font-size: var(--text-caption);
  letter-spacing: 0.08em;
}

.pay-console__items {
  margin: 0;
  padding: 0;
  list-style: none;
}

.pay-console__link {
  position: relative;
  display: flex;
  gap: 10px;
  align-items: center;
  height: 38px;
  padding: 0 var(--space-3);
  margin-bottom: 2px;
  overflow: hidden;
  color: var(--nav-ink);
  font-size: var(--text-label);
  text-decoration: none;
  border-radius: var(--radius-md);
  transition:
    color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.pay-console__icon {
  display: inline-flex;
  flex: 0 0 18px;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  color: currentcolor;
  font-size: 16px;
  opacity: 0.86;
}

.pay-console__icon :deep(svg) {
  width: 16px;
  height: 16px;
}

.pay-console__link-label {
  flex: 1;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pay-console__link:hover {
  color: var(--nav-ink-1);
  background: var(--nav-2);
}

.pay-console__link.is-active {
  color: var(--nav-accent);
  font-weight: 600;
  background: var(--nav-active-bg);
}

.pay-console__link.is-active .pay-console__icon {
  opacity: 1;
}

.pay-console__link.is-active::before {
  position: absolute;
  top: 9px;
  bottom: 9px;
  left: 0;
  width: 3px;
  content: '';
  background: var(--nav-accent);
  border-radius: var(--radius-pill);
}

.pay-console__link.is-disabled {
  color: var(--nav-ink-3);
  cursor: not-allowed;
  opacity: 0.72;
}

.pay-console__link.is-disabled:hover {
  background: transparent;
}

.pay-console__link em {
  font-style: normal;
  font-size: var(--text-caption);
}

.pay-console__link.is-home {
  margin: 0 0 6px;
}

.pay-console__footer {
  display: flex;
  gap: var(--space-2);
  align-items: center;
  padding: var(--space-3) var(--space-4);
  border-top: 1px solid var(--nav-border);
}

.pay-console__pulse {
  width: 6px;
  height: 6px;
  background: var(--up);
  border-radius: 50%;
  box-shadow: 0 0 0 3px var(--up-soft);
}

.pay-console__env {
  color: var(--nav-ink-3);
  font-size: var(--text-caption);
  letter-spacing: 0.06em;
}

/* ── 折叠态：只剩图标 ─────────────────────────────────── */
.pay-console.is-icon .pay-console__sider {
  flex-basis: 72px;
  width: 72px;
}

.pay-console.is-icon .pay-console__brand {
  justify-content: center;
  padding: 0;
}

.pay-console.is-icon .pay-console__brand-text,
.pay-console.is-icon .pay-console__section-title,
.pay-console.is-icon .pay-console__link-label,
.pay-console.is-icon .pay-console__env {
  display: none;
}

.pay-console.is-icon .pay-console__collapse {
  display: none;
}

.pay-console.is-icon .pay-console__link {
  justify-content: center;
  height: 40px;
  padding: 0;
}

.pay-console.is-icon .pay-console__section + .pay-console__section {
  padding-top: var(--space-1);
  margin-top: var(--space-1);
  border-top: 1px solid var(--nav-border);
}

.pay-console.is-icon .pay-console__footer {
  justify-content: center;
  padding: var(--space-3) 0;
}

/* ── 主区 ─────────────────────────────────────────────── */
.pay-console__main {
  position: relative;
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
}

.pay-console__header {
  position: sticky;
  top: 0;
  z-index: 10;
  display: flex;
  gap: var(--space-4);
  align-items: center;
  justify-content: space-between;
  height: 60px;
  padding: 0 var(--space-6);
  background: var(--glass-bg);
  border-bottom: 1px solid var(--border);
  backdrop-filter: blur(var(--glass-blur)) saturate(1.2);
}

.pay-console__lead {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  min-width: 0;
}

.pay-console__icon-btn {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  padding: 0;
  color: var(--ink-2);
  font-size: 16px;
  background: var(--panel);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out);
}

.pay-console__icon-btn:hover {
  color: var(--accent);
  border-color: var(--accent);
}

.pay-console__crumbs {
  display: flex;
  gap: var(--space-2);
  align-items: baseline;
  min-width: 0;
}

.pay-console__crumb-section {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  white-space: nowrap;
}

.pay-console__crumb-sep {
  color: var(--border-strong);
}

.pay-console__header-title {
  overflow: hidden;
  color: var(--ink-1);
  font-weight: 650;
  font-size: var(--text-section);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pay-console__user {
  display: flex;
  flex: 0 0 auto;
  gap: var(--space-2);
  align-items: center;
}

.pay-console__search {
  display: flex;
  gap: 8px;
  align-items: center;
  width: 280px;
  height: 34px;
  padding: 0 10px;
  color: var(--ink-3);
  font-family: inherit;
  font-size: var(--text-label);
  text-align: left;
  background: var(--panel-2);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  cursor: pointer;
  transition:
    border-color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.pay-console__search:hover {
  background: var(--panel);
  border-color: var(--border-strong);
}

.pay-console__search:focus-visible {
  border-color: var(--accent);
  outline: none;
  box-shadow: 0 0 0 3px var(--focus-ring);
}

.pay-console__search-ph {
  flex: 1;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pay-console__search-icon {
  color: var(--ink-4);
  font-size: 14px;
}

.pay-console__search-kbd {
  padding: 1px 5px;
  color: var(--ink-4);
  font-family: var(--font-mono);
  font-size: 11px;
  line-height: 16px;
  background: var(--panel);
  border: 1px solid var(--border);
  border-radius: 4px;
}

.pay-console__theme {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  padding: 0;
  color: var(--ink-2);
  font-size: 16px;
  background: var(--panel);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out),
    transform var(--dur-base) var(--ease-spring);
}

.pay-console__theme:hover {
  color: var(--accent);
  border-color: var(--accent);
  transform: rotate(-8deg);
}

.pay-console__usermenu {
  position: relative;
}

.pay-console__user-trigger {
  display: flex;
  gap: 8px;
  align-items: center;
  height: 34px;
  padding: 0 8px 0 4px;
  color: var(--ink-2);
  list-style: none;
  cursor: pointer;
  border: 1px solid transparent;
  border-radius: var(--radius-pill);
  transition:
    background-color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out);
}

.pay-console__user-trigger::-webkit-details-marker {
  display: none;
}

.pay-console__user-trigger:hover {
  background: var(--panel);
  border-color: var(--border);
}

.pay-console__avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  color: #fff;
  font-weight: 700;
  font-size: 12px;
  background: var(--brand-gradient);
  border-radius: 50%;
}

.pay-console__user-name {
  max-width: 120px;
  overflow: hidden;
  color: var(--ink-2);
  font-size: var(--text-label);
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pay-console__caret {
  color: var(--ink-4);
  font-size: 10px;
}

.pay-console__user-panel {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  z-index: 30;
  width: 216px;
  padding: var(--space-3);
  background: var(--panel);
  border: 1px solid var(--border);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-3);
}

.pay-console__user-meta {
  margin: 0;
  color: var(--ink-1);
  font-weight: 600;
  font-size: var(--text-label);
}

.pay-console__user-hint {
  margin: var(--space-1) 0 var(--space-3);
  color: var(--ink-3);
  font-size: var(--text-caption);
}

.pay-console__logout {
  display: flex;
  gap: 6px;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 32px;
  color: var(--down);
  font-family: inherit;
  font-size: var(--text-label);
  background: var(--down-soft);
  border: 1px solid var(--down-border);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    filter var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.pay-console__readonly {
  padding: var(--space-2) var(--space-6);
  color: var(--warn);
  font-size: var(--text-label);
  background: var(--warn-soft);
  border-bottom: 1px solid var(--warn-border);
}

.pay-console__content {
  position: relative;
  flex: 1;
  padding: var(--space-6) var(--space-6) var(--space-10);
  overflow: auto;
}

/* ── 命令面板 ─────────────────────────────────────────── */
.pay-console__palette-scrim {
  position: fixed;
  inset: 0;
  z-index: 80;
  display: flex;
  align-items: flex-start;
  justify-content: center;
  padding: 12vh var(--space-4) var(--space-4);
  background: var(--scrim);
  backdrop-filter: blur(3px);
}

.pay-console__palette {
  width: min(560px, 100%);
  overflow: hidden;
  background: var(--panel);
  border: 1px solid var(--border);
  border-radius: var(--radius-xl);
  box-shadow: var(--shadow-3);
}

.pay-console__palette-search {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 0 var(--space-4);
  height: 52px;
  color: var(--ink-4);
  border-bottom: 1px solid var(--border);
}

.pay-console__palette-input {
  flex: 1;
  min-width: 0;
  height: 100%;
  color: var(--ink-1);
  font-family: inherit;
  font-size: var(--text-body);
  background: transparent;
  border: 0;
  outline: none;
}

.pay-console__palette-list {
  max-height: 360px;
  padding: var(--space-2);
  margin: 0;
  overflow-y: auto;
  list-style: none;
}

.pay-console__palette-empty {
  padding: var(--space-4);
  color: var(--ink-3);
  font-size: var(--text-label);
  text-align: center;
}

.pay-console__palette-item {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 10px var(--space-3);
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label);
  text-align: left;
  background: transparent;
  border: 0;
  border-radius: var(--radius-md);
  cursor: pointer;
}

.pay-console__palette-item.is-active {
  color: var(--accent);
  background: var(--accent-soft);
}

.pay-console__palette-label {
  font-weight: 600;
}

.pay-console__palette-trail {
  overflow: hidden;
  color: var(--ink-4);
  font-size: var(--text-caption);
  white-space: nowrap;
  text-overflow: ellipsis;
}

/* ── 抽屉态（<768px） ─────────────────────────────────── */
.pay-console__scrim {
  position: fixed;
  inset: 0;
  z-index: 40;
  background: var(--scrim);
  backdrop-filter: blur(2px);
  animation: pay-console-fade var(--dur-base) var(--ease-out);
}

.pay-console.is-mobile .pay-console__sider {
  position: fixed;
  top: 0;
  bottom: 0;
  left: 0;
  z-index: 50;
  width: 272px;
  transform: translate3d(-104%, 0, 0);
  border-radius: 0 var(--radius-lg) var(--radius-lg) 0;
  box-shadow: var(--shadow-3);
  transition: transform var(--dur-base) var(--ease-out);
}

.pay-console.is-mobile.is-drawer-open .pay-console__sider {
  transform: translate3d(0, 0, 0);
}

.pay-console.is-mobile .pay-console__header {
  height: 56px;
  padding: 0 var(--space-4);
}

.pay-console.is-mobile .pay-console__content {
  padding: var(--space-4);
}

.pay-console.is-mobile .pay-console__search,
.pay-console.is-mobile .pay-console__user-name,
.pay-console.is-mobile .pay-console__caret {
  display: none;
}

@keyframes pay-console-fade {
  from {
    opacity: 0;
  }

  to {
    opacity: 1;
  }
}

@media (width <= 1100px) {
  .pay-console__search {
    width: 200px;
  }
}

@media (width <= 900px) {
  .pay-console__search {
    display: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .pay-console__scrim {
    animation: none;
  }

  .pay-console__theme:hover {
    transform: none;
  }
}
</style>
