<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { Component } from 'vue'
import type { CrumbSegment, TabItem, VisibleMenuItem, VisibleMenuSection } from '@pos-web/access'
import { activeMenuKeys, flattenLeaves, resolveCrumbs } from '@pos-web/access'
import { motion } from 'motion-v'
import {
  AccountBookOutlined,
  ApiOutlined,
  AppstoreOutlined,
  ArrowLeftOutlined,
  BulbFilled,
  BulbOutlined,
  CloseOutlined,
  ClockCircleOutlined,
  CrownOutlined,
  DatabaseOutlined,
  DownOutlined,
  ExportOutlined,
  FileTextOutlined,
  FolderOpenOutlined,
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
 * 一条外部检索结果（业务对象：商户号 / 订单号 / 单号）。
 * 由端注入检索器，布局壳只负责分组渲染与键盘导航。
 */
export interface CommandResult {
  readonly key: string
  readonly label: string
  readonly hint?: string
  readonly path: string
}

/**
 * 四端共用布局壳（F10 §1.2、§2.1；V7 视觉规范 §8；规范 §5.6–§5.8）。
 *
 * 骨架职责（本轮重写的部分）：
 *   1. **三级导航**：一级 = 图标容器 + 加粗 38px（可展开）/ 二级 = 34px 可展开分组 /
 *      三级 = 34px + 21px 缩进 + 左侧引导线 + 圆点 + 激活 2px 主色条；
 *   2. **默认展开**：首次进入自动展开当前路由全部祖先；首页则展开第一个有权限的一级；
 *      二次进入恢复用户偏好；提供「折叠全部」；
 *   3. **面包屑结构化可点**：一级/二级是分组（不可点），列表页段可点且回列表不带筛选；
 *   4. **多页签条**：只对页面级叶子生效，上限 8，持久化，关闭激活右邻；
 *   5. **命令面板分组检索**：页面 + 业务对象；`↑↓ / Enter / Esc`；修掉 `paletteIndex`
 *      在异步结果刷新时被重置的 bug（只在输入变化时重置）；
 *   6. **返回语义**：有 `from` 时显示「← 返回 XXX」，否则不显示；
 *   7. **顶部说明条**由 `PayFlowDoc` 自己压成一行（见该组件样式）。
 *
 * 菜单已由 access 按权限与数据域裁剪；本组件只渲染，不重新判定权限。
 */
const props = withDefaults(
  defineProps<{
    title: string
    menus: readonly VisibleMenuSection[]
    activePath?: string
    /** 当前 query；用于 `?tab=` 子入口的高亮与面包屑判定。 */
    activeQuery?: Readonly<Record<string, unknown>>
    userName?: string
    readonly?: boolean
    /** 关闭主题切换按钮（如收银台等不应有偏好的场景）。 */
    hideThemeToggle?: boolean
    /** 顶栏搜索框占位文案；传空串则不渲染搜索入口。 */
    searchPlaceholder?: string
    /** 多页签列表；不传则不渲染页签条。 */
    tabs?: readonly TabItem[]
    /** 当前激活页签 path。 */
    activeTab?: string
    /** 面包屑末段兜底标题（菜单里找不到时用）。 */
    crumbTitle?: string
    /** 返回按钮文案；为空则不渲染（菜单直达不该有"上一级"）。 */
    backLabel?: string
    /** 业务对象检索器（商户号/订单号）。返回结果按 `label` 渲染在「单号」分组。 */
    commandSearch?: (keyword: string) => Promise<readonly CommandResult[]>
  }>(),
  {
    activePath: '',
    activeQuery: () => ({}),
    userName: '',
    readonly: false,
    hideThemeToggle: false,
    searchPlaceholder: '搜索页面、商户、订单号…',
    tabs: undefined,
    activeTab: '',
    crumbTitle: '',
    backLabel: '',
    commandSearch: undefined
  }
)

const emit = defineEmits<{
  navigate: [path: string]
  logout: []
  back: []
  'close-tab': [path: string]
  'select-tab': [path: string]
  'close-other-tabs': [path: string]
  'close-right-tabs': [path: string]
}>()

/** 侧栏折叠状态持久化键；改名会让老用户的偏好丢失。 */
const NAV_COLLAPSED_KEY = 'pos-web:nav-collapsed'
const NAV_EXPANDED_KEY = 'pos-web:nav-expanded'

const collapsed = ref(false)
const drawerOpen = ref(false)
const isMobile = ref(false)

/**
 * 平板区（768–1023）：**强制**图标态。
 *
 * 这个区间横向空间不够同时容纳 220px 侧栏 + 一张 11 列表格，
 * 但用户也不需要移动端抽屉（屏幕还够宽，抽屉会显得小题大做）。
 * 因此自动收成图标态：导航仍在一处可见、内容区拿回宽度。
 *
 * 与用户手动折叠的区别：用户的选择（`collapsed`）在这个区间被"覆盖"而非"改写"，
 * 一旦回到 ≥1024，仍按用户的偏好还原 —— 否则会在用户的设置里留下一笔他没做过的改动。
 */
const isTablet = ref(false)

const iconMode = computed(() => !isMobile.value && (collapsed.value || isTablet.value))

/* ── 面包屑：结构化，分级可点（规范 §5.6） ──────────────────── */
const crumbs = computed<readonly CrumbSegment[]>(() =>
  resolveCrumbs(props.menus, props.activePath, props.activeQuery, props.crumbTitle || props.title)
)

/** 命中菜单 key 集合：保证父页面项与它的 `?tab=` 子入口不会同时高亮。 */
const activeKeySet = computed(() =>
  activeMenuKeys(props.menus, props.activePath, props.activeQuery)
)
/** 模板里需要数组形态（`includes` / 传 prop）。 */
const activeKeys = computed<readonly string[]>(() => [...activeKeySet.value])

/* ── 展开状态：一级分组 key 与二级分组 key 共用同一个集合 ─────── */
const expandedKeys = ref<string[]>(readExpanded())
/** 用户是否已保存过偏好（决定"首次进入"要不要自动展开）。 */
const hasStoredExpansion = ref(readHasStored())

function readExpanded(): string[] {
  try {
    const raw = globalThis.localStorage?.getItem(NAV_EXPANDED_KEY)
    if (!raw) return []
    const parsed: unknown = JSON.parse(raw)
    return Array.isArray(parsed) ? (parsed as string[]) : []
  } catch {
    return []
  }
}

function readHasStored(): boolean {
  try {
    return globalThis.localStorage?.getItem(NAV_EXPANDED_KEY) !== null
  } catch {
    return false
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
  hasStoredExpansion.value = true
}

/** 折叠全部：清空展开状态并记为用户偏好（否则下次进入又被自动展开）。 */
function collapseAll(): void {
  expandedKeys.value = []
  persistExpanded([])
  hasStoredExpansion.value = true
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

/**
 * 首次进入的默认展开（规范 §1、诊断 I-01）：
 * 展开当前路由的全部祖先；若在首页则展开第一个有权限的一级分组。
 * 二次进入（localStorage 已有偏好）不再干预，尊重用户选择。
 */
function applyDefaultExpansion(): void {
  if (hasStoredExpansion.value) return
  const keys = new Set<string>()
  let hit = false
  for (const section of props.menus) {
    if (section.single) continue
    if (collectAncestors(section.items, props.activePath, props.activeQuery, keys)) {
      keys.add(section.key)
      hit = true
    }
  }
  if (!hit) {
    // 首页或菜单里找不到当前路由：展开第一个非单入口的一级分组
    const first = props.menus.find((section) => !section.single && section.items.length > 0)
    if (first) keys.add(first.key)
  }
  if (keys.size > 0) {
    expandedKeys.value = [...keys]
    persistExpanded(expandedKeys.value)
  }
}

function collectAncestors(
  items: readonly VisibleMenuItem[],
  activePath: string,
  activeQuery: Readonly<Record<string, unknown>>,
  keys: Set<string>
): boolean {
  let found = false
  for (const item of items) {
    const childHit = collectAncestors(item.children ?? [], activePath, activeQuery, keys)
    if (childHit) {
      if ((item.children?.length ?? 0) > 0) keys.add(item.key)
      found = true
    }
    if (!item.path) continue
    if (item.path.split('?')[0] !== activePath) continue
    if (item.matchQuery) {
      const matched = Object.entries(item.matchQuery).every(
        ([key, value]) => activeQuery[key] === value
      )
      if (!matched) continue
    }
    found = true
  }
  return found
}

watch(
  () => [props.activePath, props.activeQuery, props.menus] as const,
  () => {
    applyDefaultExpansion()
    // 路由变化时确保当前项可见（即便用户手动折叠过，也不让当前页藏起来）
    openAncestorsOfActive()
  },
  { immediate: true }
)
onMounted(() => {
  applyDefaultExpansion()
  openAncestorsOfActive()
})

/** 自动展开 activePath 的所有祖先，保证当前页始终可见。 */
function openAncestorsOfActive(): void {
  const keys = new Set(expandedKeys.value)
  const before = keys.size
  for (const section of props.menus) {
    if (section.single) continue
    if (collectAncestors(section.items, props.activePath, props.activeQuery, keys)) {
      keys.add(section.key)
    }
  }
  if (keys.size !== before) expandedKeys.value = [...keys]
}

const initial = computed(() => props.userName.trim().slice(0, 1).toUpperCase() || '·')

/* ── 菜单图标：优先读配置里的 icon key，兜底首字标 ───────────── */
const ICONS: Readonly<Record<string, Component>> = {
  home: HomeOutlined,
  channel: AppstoreOutlined,
  'channel-manage': AppstoreOutlined,
  'source-manage': ApiOutlined,
  'source-group': ApiOutlined,
  sources: ApiOutlined,
  allocation: SwapOutlined,
  mappings: SwapOutlined,
  credentials: SafetyCertificateOutlined,
  integration: ThunderboltOutlined,
  merchant: ShopOutlined,
  sp: TeamOutlined,
  mch: ShopOutlined,
  dm: ShopOutlined,
  qualifications: FileTextOutlined,
  deactivate: ClockCircleOutlined,
  trade: SwapOutlined,
  'trade-group': SwapOutlined,
  orders: SwapOutlined,
  finance: AccountBookOutlined,
  'finance-group': AccountBookOutlined,
  'fin-settle': AccountBookOutlined,
  'fin-profit': AccountBookOutlined,
  'fin-recon': DatabaseOutlined,
  'fin-bill': FileTextOutlined,
  settlements: AccountBookOutlined,
  payouts: AccountBookOutlined,
  recon: DatabaseOutlined,
  invoices: FileTextOutlined,
  adjustments: FileTextOutlined,
  splits: SwapOutlined,
  deposits: SafetyCertificateOutlined,
  profit: AccountBookOutlined,
  rates: AccountBookOutlined,
  route: SwapOutlined,
  'route-group': SwapOutlined,
  risk: SafetyCertificateOutlined,
  'risk-group': SafetyCertificateOutlined,
  saas: CrownOutlined,
  'saas-plan': CrownOutlined,
  'saas-bill': FileTextOutlined,
  open: ApiOutlined,
  'open-group': ApiOutlined,
  'commerce-group': CrownOutlined,
  plans: CrownOutlined,
  tenants: ShopOutlined,
  bills: FileTextOutlined,
  renewals: ClockCircleOutlined,
  govern: SettingOutlined,
  'gov-org': TeamOutlined,
  'gov-ops': SettingOutlined,
  'gov-audit': FileTextOutlined,
  accounts: TeamOutlined,
  logs: FileTextOutlined,
  exports: ExportOutlined,
  'job-definitions': ClockCircleOutlined
}

function iconOf(key: string, explicit?: string): Component | null {
  return ICONS[explicit ?? key] ?? ICONS[key] ?? null
}

/**
 * 一级分组上显示的待处置总数。
 *
 * 汇总口径 = 该分组下**所有叶子菜单**的 badge 之和（含多层 children）。
 * 为什么要汇总而不只显示直属子项：一级是"折叠着"的，
 * 用户没展开时看不到任何子项的红点 —— 若不汇总，一级菜单上永远没有提示，
 * 待办就被折叠藏住了。
 *
 * 0 与 undefined 都返回 0（模板里 `> 0` 才渲染）：一个"0"的红点只会让人白跑一趟。
 */
function sectionBadge(section: VisibleMenuSection): number {
  let sum = 0
  const walk = (items: readonly VisibleMenuItem[]): void => {
    for (const item of items) {
      if (item.badge && item.badge > 0) sum += item.badge
      if (item.children) walk(item.children)
    }
  }
  walk(section.items)
  return sum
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

/* ── 命令面板：分组检索（规范 §5.8） ─────────────────────────── */
interface PaletteItem {
  readonly key: string
  readonly label: string
  readonly hint: string
  readonly path: string
  readonly group: string
}

const paletteOpen = ref(false)
const paletteQuery = ref('')
const paletteInput = ref<HTMLInputElement | null>(null)
/** 键盘光标：**扁平索引**跨组连续移动，避免"分组循环"带来的歧义。 */
const paletteIndex = ref(0)
const remoteResults = ref<readonly CommandResult[]>([])
const remoteLoading = ref(false)
let remoteSeq = 0
let debounceTimer: ReturnType<typeof setTimeout> | null = null

const pageCommands = computed<readonly PaletteItem[]>(() => {
  const leaves = flattenLeaves(props.menus).filter((leaf) => !leaf.disabled)
  return leaves.map((leaf) => ({
    key: `page:${leaf.key}`,
    label: leaf.label,
    hint: leaf.trail.join(' / '),
    path: leaf.path,
    group: '页面'
  }))
})

const paletteGroups = computed<ReadonlyArray<{ readonly title: string; readonly items: readonly PaletteItem[] }>>(() => {
  const q = paletteQuery.value.trim().toLowerCase()
  const local = q
    ? pageCommands.value.filter((item) =>
        `${item.hint} ${item.label} ${item.path}`.toLowerCase().includes(q)
      )
    : pageCommands.value
  const pages = local.slice(0, 5)
  const objects = remoteResults.value.slice(0, 5).map<PaletteItem>((item) => ({
    key: `obj:${item.key}`,
    label: item.label,
    hint: item.hint ?? '业务对象',
    path: item.path,
    group: '单号 / 商户'
  }))
  return [
    { title: '页面', items: pages },
    { title: '单号 / 商户', items: objects }
  ].filter((group) => group.items.length > 0)
})

/** 扁平化后的可选项：键盘导航与回车取它，而不是分组结构。 */
const paletteFlat = computed<readonly PaletteItem[]>(() =>
  paletteGroups.value.flatMap((group) => group.items)
)

/*
 * 只在**用户输入变化**时把光标复位。
 * 旧实现 watch 的是结果数组，异步结果一到达就把用户按 ↓ 选到的那项弹回第 1 项
 * （规范 §5.8 明确列为必须修的缺陷）。
 */
watch(paletteQuery, () => {
  paletteIndex.value = 0
  scheduleRemote(paletteQuery.value)
})

function scheduleRemote(keyword: string): void {
  if (debounceTimer) clearTimeout(debounceTimer)
  const q = keyword.trim()
  if (!props.commandSearch || q.length < 2) {
    remoteResults.value = []
    remoteLoading.value = false
    remoteSeq += 1
    return
  }
  remoteLoading.value = true
  debounceTimer = setTimeout(() => {
    const current = ++remoteSeq
    void props
      .commandSearch?.(q)
      .then((list) => {
        // 序号收敛：旧请求作废（用户已经改了关键词）
        if (current !== remoteSeq) return
        remoteResults.value = list
      })
      .catch(() => {
        if (current !== remoteSeq) return
        remoteResults.value = []
      })
      .finally(() => {
        if (current === remoteSeq) remoteLoading.value = false
      })
  }, 250)
}

async function openPalette(): Promise<void> {
  paletteOpen.value = true
  paletteQuery.value = ''
  paletteIndex.value = 0
  remoteResults.value = []
  await nextTick()
  paletteInput.value?.focus()
}

function closePalette(): void {
  paletteOpen.value = false
}

function selectPalette(index: number): void {
  const target = paletteFlat.value[index]
  if (target) onNavigate(target.path)
}

function onPaletteKeydown(event: KeyboardEvent): void {
  const total = paletteFlat.value.length
  if (event.key === 'ArrowDown') {
    event.preventDefault()
    paletteIndex.value = total === 0 ? 0 : (paletteIndex.value + 1) % total
  } else if (event.key === 'ArrowUp') {
    event.preventDefault()
    paletteIndex.value = total === 0 ? 0 : (paletteIndex.value - 1 + total) % total
  } else if (event.key === 'Enter') {
    event.preventDefault()
    selectPalette(paletteIndex.value)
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

/* ── 多页签：右键菜单（关闭/关闭其他/关闭右侧） ─────────────── */
const tabMenu = ref<{ path: string; x: number; y: number } | null>(null)

function openTabMenu(event: MouseEvent, path: string): void {
  event.preventDefault()
  tabMenu.value = { path, x: event.clientX, y: event.clientY }
}

function closeTabMenu(): void {
  tabMenu.value = null
}

function runTabAction(action: 'close' | 'others' | 'right', path: string): void {
  tabMenu.value = null
  if (action === 'close') emit('close-tab', path)
  else if (action === 'others') emit('close-other-tabs', path)
  else emit('close-right-tabs', path)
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

  /* 平板区 768–1023：自动图标态（不改写用户的折叠偏好） */
  mediaDisposers.push(
    watchMedia('(min-width: 768px) and (max-width: 1023px)', (matches) => {
      isTablet.value = matches
    })
  )

  stopSystemWatch = watchSystemTheme((theme) => {
    if (preference.value === 'auto') {
      resolved.value = theme
      applyTheme(theme)
    }
  })

  globalThis.addEventListener?.('keydown', onGlobalKeydown)
  globalThis.addEventListener?.('click', closeTabMenu)
})

onBeforeUnmount(() => {
  stopSystemWatch?.()
  stopSystemWatch = null
  for (const dispose of mediaDisposers) dispose()
  mediaDisposers.length = 0
  if (debounceTimer) clearTimeout(debounceTimer)
  globalThis.removeEventListener?.('keydown', onGlobalKeydown)
  globalThis.removeEventListener?.('click', closeTabMenu)
})

/** 窄屏换页后自动收起抽屉与面板，避免遮住新页面。 */
watch(
  () => props.activePath,
  () => {
    drawerOpen.value = false
    paletteOpen.value = false
    tabMenu.value = null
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
          <!-- 一级单入口（首页）：图标容器 + 加粗 38px -->
          <a
            v-if="section.single && section.items[0]?.path"
            class="pay-console__level1 is-single"
            :class="{ 'is-active': section.items[0].path === activePath }"
            :href="section.items[0].path"
            :aria-current="section.items[0].path === activePath ? 'page' : undefined"
            :title="section.label"
            @click.prevent="onNavigate(section.items[0].path)"
          >
            <span class="pay-console__badge" aria-hidden="true">
              <component :is="iconOf(section.key, section.icon) ?? HomeOutlined" />
            </span>
            <span class="pay-console__level1-label">{{ section.label }}</span>
            <span
              v-if="sectionBadge(section) > 0"
              class="pay-console__level1-badge"
              :title="`待处置 ${sectionBadge(section)} 项`"
            >
              {{ sectionBadge(section) > 99 ? '99+' : sectionBadge(section) }}
            </span>
          </a>

          <!-- 一级分组：图标容器 + 加粗 38px + 折叠箭头 -->
          <template v-else>
            <button
              type="button"
              class="pay-console__level1"
              :class="{ 'is-open': expandedKeys.includes(section.key), 'is-active': section.items.some((item) => activeKeySet.has(item.key)) }"
              :aria-expanded="expandedKeys.includes(section.key)"
              :title="section.label"
              @click="toggleGroup(section.key)"
            >
              <span class="pay-console__badge" aria-hidden="true">
                <component :is="iconOf(section.key, section.icon) ?? FolderOpenOutlined" />
              </span>
              <span class="pay-console__level1-label">{{ section.label }}</span>
              <!-- 一级分组的待处置数：汇总其下所有子项的 badge（见 App.vue 的注入逻辑） -->
              <span
                v-if="sectionBadge(section) > 0"
                class="pay-console__level1-badge"
                :title="`待处置 ${sectionBadge(section)} 项`"
              >
                {{ sectionBadge(section) > 99 ? '99+' : sectionBadge(section) }}
              </span>
              <DownOutlined
                class="pay-console__level1-caret"
                :class="{ 'is-open': expandedKeys.includes(section.key) }"
                aria-hidden="true"
              />
            </button>
            <ul v-if="expandedKeys.includes(section.key)" class="pay-console__items">
              <MenuNode
                v-for="item in section.items"
                :key="item.key"
                :item="item"
                :depth="2"
                :icon-mode="iconMode"
                :active-path="activePath"
                :active-keys="activeKeys"
                :expanded-keys="expandedKeys"
                @navigate="onNavigate"
                @toggle="toggleGroup"
                @expand="onExpandFromIcon"
              />
            </ul>
          </template>
        </section>
      </nav>

      <div class="pay-console__footer">
        <span class="pay-console__pulse" aria-hidden="true" />
        <span class="pay-console__env">生产环境</span>
        <button
          v-if="!iconMode && !isMobile"
          type="button"
          class="pay-console__foldall"
          title="折叠全部导航分组"
          @click="collapseAll"
        >
          折叠全部
        </button>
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
          <button
            v-if="backLabel && !isMobile"
            type="button"
            class="pay-console__back"
            @click="emit('back')"
          >
            <ArrowLeftOutlined aria-hidden="true" />
            <span>{{ backLabel }}</span>
          </button>
          <nav class="pay-console__crumbs" aria-label="面包屑">
            <template v-for="(segment, index) in crumbs" :key="`${segment.label}-${index}`">
              <span v-if="index > 0" class="pay-console__crumb-sep" aria-hidden="true">/</span>
              <a
                v-if="segment.path && index < crumbs.length - 1"
                class="pay-console__crumb-link"
                :href="segment.path"
                @click.prevent="onNavigate(segment.path)"
              >
                {{ segment.label }}
              </a>
              <strong
                v-else-if="index === crumbs.length - 1"
                class="pay-console__header-title"
                aria-current="page"
              >
                {{ segment.label }}
              </strong>
              <span v-else class="pay-console__crumb-section">{{ segment.label }}</span>
            </template>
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

      <!-- 多页签条：位于顶栏下方、内容区上方（规范 §5.7 交互形态） -->
      <!-- 多页签条：语义上是「已打开页面的导航」而不是「一组标签页」，
           所以用 <nav> + aria-current 而不是 tablist/tab ——
           它们各自是独立 URL，点开是导航不是切换面板。 -->
      <nav
        v-if="tabs && tabs.length > 1 && !isMobile"
        class="pay-console__tabs"
        aria-label="已打开的页面"
      >
        <div
          v-for="tab in tabs"
          :key="tab.path"
          class="pay-console__tab"
          :class="{ 'is-active': tab.path === activeTab }"
        >
          <button
            type="button"
            class="pay-console__tab-btn"
            :aria-current="tab.path === activeTab ? 'page' : undefined"
            :title="tab.title"
            @click="emit('select-tab', tab.path)"
            @contextmenu="openTabMenu($event, tab.path)"
          >
            <span class="pay-console__tab-label">{{ tab.title }}</span>
          </button>
          <button
            v-if="!tab.pinned"
            type="button"
            class="pay-console__tab-close"
            :aria-label="`关闭 ${tab.title}`"
            @click.stop="emit('close-tab', tab.path)"
          >
            <CloseOutlined aria-hidden="true" />
          </button>
        </div>
      </nav>

      <div v-if="readonly" class="pay-console__readonly">只读浏览：当前会话无写权限</div>

      <main id="pay-console-content" class="pay-console__content">
        <slot />
      </main>
    </div>

    <div
      v-if="tabMenu"
      class="pay-console__tabmenu"
      :style="{ left: `${tabMenu.x}px`, top: `${tabMenu.y}px` }"
      role="menu"
    >
      <button type="button" role="menuitem" @click="runTabAction('close', tabMenu.path)">关闭</button>
      <button type="button" role="menuitem" @click="runTabAction('others', tabMenu.path)">关闭其他</button>
      <button type="button" role="menuitem" @click="runTabAction('right', tabMenu.path)">关闭右侧</button>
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
        aria-label="全局搜索"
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
            placeholder="页面名，或粘贴商户号 / 订单号…"
            autocomplete="off"
            aria-controls="palette-results"
            @keydown="onPaletteKeydown"
          />
          <span v-if="remoteLoading" class="pay-console__palette-loading">检索中…</span>
          <kbd v-else class="pay-console__search-kbd" aria-hidden="true">Esc</kbd>
        </div>
        <div id="palette-results" class="pay-console__palette-list" role="listbox" aria-label="匹配结果">
          <p v-if="paletteFlat.length === 0" class="pay-console__palette-empty">
            没有匹配的页面或单号。试试：粘贴完整单号，或输入页面名（如 结算）
          </p>
          <template v-for="group in paletteGroups" :key="group.title">
            <p class="pay-console__palette-group" role="group" :aria-label="group.title">
              {{ group.title }}
              <span class="pay-console__palette-count">{{ group.items.length }}</span>
            </p>
            <button
              v-for="item in group.items"
              :key="item.key"
              type="button"
              class="pay-console__palette-item"
              :class="{ 'is-active': paletteFlat.indexOf(item) === paletteIndex }"
              role="option"
              :aria-selected="paletteFlat.indexOf(item) === paletteIndex"
              @mouseenter="paletteIndex = paletteFlat.indexOf(item)"
              @click="selectPalette(paletteFlat.indexOf(item))"
            >
              <span class="pay-console__palette-label">{{ item.label }}</span>
              <span class="pay-console__palette-trail">{{ item.hint }}</span>
            </button>
          </template>
        </div>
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
  flex: 0 0 248px;
  flex-direction: column;
  width: 248px;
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
  height: 56px;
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
  padding: var(--space-2) var(--space-2) var(--space-6);
  overflow-y: auto;
  overscroll-behavior-y: contain;
}

/* 一级分组之间用 1px 分隔 + 8px 间距，形成"章节"感（诊断 §1.2） */
.pay-console__section + .pay-console__section {
  padding-top: var(--space-2);
  margin-top: var(--space-2);
  border-top: 1px solid var(--nav-border);
}

/* 一级入口：图标容器 + 加粗 38px */
.pay-console__level1 {
  display: flex;
  gap: 9px;
  align-items: center;
  width: 100%;
  height: 38px;
  padding: 0 var(--space-2);
  color: var(--nav-ink-1);
  font-family: inherit;
  font-weight: 650;
  font-size: var(--text-label);
  text-align: left;
  text-decoration: none;
  background: transparent;
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.pay-console__level1:hover {
  background: var(--nav-2);
}

.pay-console__level1.is-active {
  color: var(--nav-accent);
}

.pay-console__level1.is-single {
  margin-bottom: 4px;
}

/* 图标容器：24px 圆角方块，深一档底色——一级与二级的"重量差"主要靠它 */
.pay-console__badge {
  display: inline-flex;
  flex: 0 0 24px;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  color: var(--nav-ink);
  font-size: 14px;
  background: var(--nav-2);
  border-radius: 7px;
}

.pay-console__level1.is-active .pay-console__badge {
  color: var(--nav-accent);
  background: var(--nav-active-bg);
}

.pay-console__badge :deep(svg) {
  width: 14px;
  height: 14px;
}

.pay-console__level1-label {
  flex: 1;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.pay-console__level1-caret {
  color: var(--nav-ink-3);
  font-size: 9px;
  transition: transform var(--dur-fast) var(--ease-out);
}

.pay-console__level1-caret.is-open {
  transform: rotate(180deg);
}

.pay-console__items {
  padding: 2px 0 0 6px;
  margin: 0;
  list-style: none;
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
  flex: 1;
  color: var(--nav-ink-3);
  font-size: var(--text-micro);
  letter-spacing: 0.06em;
}

.pay-console__foldall {
  padding: 2px 6px;
  color: var(--nav-ink-3);
  font-family: inherit;
  font-size: var(--text-micro);
  background: transparent;
  border: 1px solid var(--nav-border);
  border-radius: var(--radius-xs);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out);
}

.pay-console__foldall:hover {
  color: var(--nav-ink-1);
  border-color: var(--nav-3);
}

/* ── 折叠态：只剩图标 ─────────────────────────────────── */
.pay-console.is-icon .pay-console__sider {
  flex-basis: 68px;
  width: 68px;
}

.pay-console.is-icon .pay-console__brand {
  justify-content: center;
  padding: 0;
}

.pay-console.is-icon .pay-console__brand-text,
.pay-console.is-icon .pay-console__level1-label,
.pay-console.is-icon .pay-console__level1-caret,
.pay-console.is-icon .pay-console__env {
  display: none;
}

.pay-console.is-icon .pay-console__collapse {
  display: none;
}

.pay-console.is-icon .pay-console__level1 {
  justify-content: center;
  height: 40px;
  padding: 0;
}

.pay-console.is-icon .pay-console__section + .pay-console__section {
  padding-top: var(--space-1);
  margin-top: var(--space-1);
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
  height: 56px;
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
  background: var(--surface-1);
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

/* 返回按钮：文字含目标页名，不用光秃秃的"返回"（规范 §5.4） */
.pay-console__back {
  display: inline-flex;
  flex: 0 0 auto;
  gap: 5px;
  align-items: center;
  height: 30px;
  padding: 0 10px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label-sm);
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    color var(--dur-fast) var(--ease-out),
    border-color var(--dur-fast) var(--ease-out);
}

.pay-console__back:hover {
  color: var(--accent);
  border-color: var(--accent);
}

.pay-console__crumbs {
  display: flex;
  gap: 6px;
  align-items: baseline;
  min-width: 0;
}

.pay-console__crumb-section {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  white-space: nowrap;
}

/* 可点段：hover 才出下划线，静止态不与末段争视觉权重 */
.pay-console__crumb-link {
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  text-decoration: none;
  white-space: nowrap;
  transition: color var(--dur-fast) var(--ease-out);
}

.pay-console__crumb-link:hover {
  color: var(--accent);
  text-decoration: underline;
}

.pay-console__crumb-sep {
  color: var(--border-strong);
  font-size: var(--text-label-sm);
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
  width: 268px;
  height: 32px;
  padding: 0 10px;
  color: var(--ink-3);
  font-family: inherit;
  font-size: var(--text-label);
  text-align: left;
  background: var(--surface-2);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  cursor: pointer;
  transition:
    border-color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.pay-console__search:hover {
  background: var(--surface-1);
  border-color: var(--border-strong);
}

.pay-console__search:focus-visible {
  border-color: var(--accent);
  outline: none;
  box-shadow: var(--ring-focus);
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
  font-size: 10px;
  line-height: 15px;
  background: var(--surface-1);
  border: 1px solid var(--border);
  border-radius: 4px;
}

.pay-console__theme {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  padding: 0;
  color: var(--ink-2);
  font-size: 15px;
  background: var(--surface-1);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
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
  height: 32px;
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
  background: var(--surface-1);
  border-color: var(--border);
}

.pay-console__avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  color: #fff;
  font-weight: 700;
  font-size: 11px;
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
  font-size: 9px;
}

.pay-console__user-panel {
  position: absolute;
  top: calc(100% + 8px);
  right: 0;
  z-index: 30;
  width: 216px;
  padding: var(--space-3);
  background: var(--surface-3);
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
  font-size: var(--text-micro);
}

.pay-console__logout {
  display: flex;
  gap: 6px;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 30px;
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

/* ── 多页签条：36px，浅底 + 当前页签与内容区同色（"文件夹"隐喻） ── */
.pay-console__tabs {
  display: flex;
  flex: 0 0 auto;
  gap: 2px;
  align-items: stretch;
  height: 36px;
  padding: 0 var(--space-4);
  overflow-x: auto;
  background: var(--surface-2);
  border-bottom: 1px solid var(--border);
  scrollbar-width: none;
}

.pay-console__tabs::-webkit-scrollbar {
  display: none;
}

.pay-console__tab {
  display: flex;
  flex: 0 0 auto;
  align-items: center;
  max-width: 200px;
  padding: 0 4px 0 10px;
  color: var(--ink-3);
  border-radius: var(--radius-sm) var(--radius-sm) 0 0;
  transition:
    color var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.pay-console__tab:hover {
  color: var(--ink-1);
  background: var(--nav-2);
}

/* 激活页签：与内容区同底色 + 底部 2px 主色条，形成"当前文件夹" */
.pay-console__tab.is-active {
  color: var(--ink-1);
  background: var(--surface-1);
  box-shadow: inset 0 -2px 0 var(--accent);
}

.pay-console__tab-btn {
  display: inline-flex;
  align-items: center;
  min-width: 0;
  height: 100%;
  padding: 0;
  color: inherit;
  font-family: inherit;
  font-size: var(--text-label-sm);
  font-weight: var(--weight-medium);
  white-space: nowrap;
  background: transparent;
  border: 0;
  cursor: pointer;
}

.pay-console__tab.is-active .pay-console__tab-btn {
  font-weight: var(--weight-semibold);
}

.pay-console__tab-label {
  overflow: hidden;
  text-overflow: ellipsis;
}

.pay-console__tab-close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  margin-left: 4px;
  padding: 0;
  color: var(--ink-4);
  font-size: 9px;
  background: transparent;
  border: 0;
  border-radius: var(--radius-xs);
  cursor: pointer;
  opacity: 0;
  transition:
    opacity var(--dur-fast) var(--ease-out),
    background-color var(--dur-fast) var(--ease-out);
}

.pay-console__tab-close:hover {
  color: var(--down);
  background: var(--down-soft);
}

.pay-console__tab-close:focus-visible {
  opacity: 1;
}

.pay-console__tab:hover .pay-console__tab-close,
.pay-console__tab.is-active .pay-console__tab-close {
  opacity: 1;
}

.pay-console__tabmenu {
  position: fixed;
  z-index: 90;
  display: flex;
  flex-direction: column;
  min-width: 132px;
  padding: 4px;
  background: var(--surface-3);
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-3);
}

.pay-console__tabmenu button {
  padding: 6px 10px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label-sm);
  text-align: left;
  background: transparent;
  border: 0;
  border-radius: var(--radius-xs);
  cursor: pointer;
}

.pay-console__tabmenu button:hover {
  color: var(--accent);
  background: var(--accent-soft);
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
  padding: var(--space-5) var(--space-6) var(--space-8);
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
  width: min(580px, 100%);
  overflow: hidden;
  background: var(--surface-3);
  border: 1px solid var(--border);
  border-radius: var(--radius-xl);
  box-shadow: var(--shadow-4);
}

.pay-console__palette-search {
  display: flex;
  gap: 10px;
  align-items: center;
  height: 50px;
  padding: 0 var(--space-4);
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

.pay-console__palette-loading {
  color: var(--ink-3);
  font-size: var(--text-micro);
  white-space: nowrap;
}

.pay-console__palette-list {
  max-height: 380px;
  padding: var(--space-2);
  overflow-y: auto;
}

.pay-console__palette-group {
  display: flex;
  gap: 6px;
  align-items: center;
  margin: var(--space-2) 0 4px;
  padding: 0 10px;
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-micro);
  letter-spacing: 0.06em;
}

.pay-console__palette-count {
  padding: 0 5px;
  color: var(--ink-3);
  font-size: 10px;
  line-height: 14px;
  background: var(--surface-2);
  border-radius: var(--radius-pill);
}

.pay-console__palette-empty {
  padding: var(--space-4);
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label-sm);
  line-height: 1.6;
  text-align: center;
}

.pay-console__palette-item {
  display: flex;
  gap: var(--space-3);
  align-items: center;
  justify-content: space-between;
  width: 100%;
  padding: 8px 10px;
  color: var(--ink-2);
  font-family: inherit;
  font-size: var(--text-label);
  text-align: left;
  background: transparent;
  border: 0;
  border-radius: var(--radius-sm);
  cursor: pointer;
}

.pay-console__palette-item.is-active {
  color: var(--accent);
  background: var(--accent-soft);
}

.pay-console__palette-label {
  font-weight: 600;
  white-space: nowrap;
}

.pay-console__palette-trail {
  overflow: hidden;
  color: var(--ink-4);
  font-size: var(--text-micro);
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
  height: 52px;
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
    width: 190px;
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

  .pay-console__level1-caret,
  .pay-console__tab-close {
    transition: none;
  }
}
</style>
