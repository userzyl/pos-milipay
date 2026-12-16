import { computed, ref, type ComputedRef, type Ref } from 'vue'

/**
 * 多页签导航状态（规范 §5.7、§10.3）。
 *
 * 纯状态，不依赖 router、不依赖 UI：
 * - 页签身份 = `path`（**不含 query**），query 是视图状态，随激活同步；
 * - 只对「页面级叶子」生效（由调用方用 `isPageLevelPath` 判过再 open）；
 * - 上限 8，超出替换最久未激活的；
 * - 持久化到 `pos-web:tabs:<end>`，7 天过期。
 */

export interface TabItem {
  /** 不含 query 的路径，作为页签身份。 */
  readonly path: string
  readonly title: string
  /** 视图状态；随激活同步。 */
  readonly query: Readonly<Record<string, string>>
  readonly lastActiveAt: number
  /** 固定页签（首页）不可关闭，永远第 1 个。 */
  readonly pinned?: boolean
}

export interface TabStoreApi {
  readonly tabs: Ref<readonly TabItem[]>
  /** 当前激活的 path。 */
  readonly active: Ref<string | null>
  readonly count: ComputedRef<number>
  /** 打开/激活页签；query 会覆盖该页签已有的视图状态。 */
  open(path: string, title: string, query?: Readonly<Record<string, string>>): void
  /** 关闭页签；返回应激活的 path（右邻 → 左邻 → 首页 → null）。 */
  close(path: string): string | null
  closeOthers(path: string): void
  closeRight(path: string): void
  /** 页面在 `watch(route.query)` 里调用，把当前视图状态写回页签。 */
  syncQuery(path: string, query: Readonly<Record<string, string>>): void
  /** 当前路由变化时只更新 lastActiveAt，不新增页签。 */
  touch(path: string): void
  hydrate(): void
}

export const TABS_MAX = 8
const TTL_MS = 7 * 24 * 60 * 60 * 1000

export function tabsStorageKey(end: string): string {
  return `pos-web:tabs:${end}`
}

function normalizeQuery(query: Readonly<Record<string, unknown>> | undefined): Record<string, string> {
  const out: Record<string, string> = {}
  if (!query) return out
  for (const [key, value] of Object.entries(query)) {
    if (typeof value === 'string') out[key] = value
    else if (typeof value === 'number' || typeof value === 'boolean') out[key] = String(value)
  }
  return out
}

interface StoredTab {
  readonly path: string
  readonly title: string
  readonly query: Record<string, string>
  readonly lastActiveAt: number
  readonly pinned?: boolean
}

function readStored(key: string, now: number): readonly TabItem[] {
  try {
    const raw = globalThis.localStorage?.getItem(key)
    if (!raw) return []
    const parsed: unknown = JSON.parse(raw)
    if (!Array.isArray(parsed)) return []
    return (parsed as StoredTab[])
      .filter(
        (item) =>
          item &&
          typeof item.path === 'string' &&
          typeof item.title === 'string' &&
          typeof item.lastActiveAt === 'number' &&
          now - item.lastActiveAt < TTL_MS
      )
      .slice(0, TABS_MAX)
      .map((item) => ({
        path: item.path,
        title: item.title,
        query: item.query ?? {},
        lastActiveAt: item.lastActiveAt,
        ...(item.pinned === true ? { pinned: true } : {})
      }))
  } catch {
    return []
  }
}

function writeStored(key: string, tabs: readonly TabItem[]): void {
  try {
    globalThis.localStorage?.setItem(key, JSON.stringify(tabs))
  } catch {
    /* 隐私模式等存储不可用：只影响"关掉浏览器还留着"，不报错 */
  }
}

export interface TabStoreOptions {
  readonly end: string
  readonly homePath: string
  readonly homeTitle?: string
  /** 注入时钟便于单测。 */
  readonly now?: () => number
}

/**
 * 创建一端的页签仓库。
 *
 * 首页固定为第 1 个页签且不可关闭（`pinned`）：防止用户全关后没有落点。
 */
export function createTabStore(options: TabStoreOptions): TabStoreApi {
  const now = options.now ?? (() => Date.now())
  const key = tabsStorageKey(options.end)
  const home: TabItem = {
    path: options.homePath,
    title: options.homeTitle ?? '首页',
    query: {},
    lastActiveAt: now(),
    pinned: true
  }
  const tabs = ref<readonly TabItem[]>([home])
  const active = ref<string | null>(options.homePath)

  function persist(): void {
    writeStored(key, tabs.value)
  }

  function dropStale(list: readonly TabItem[]): readonly TabItem[] {
    const alive = list.filter((item) => item.pinned || now() - item.lastActiveAt < TTL_MS)
    return alive.length > 0 ? alive : [home]
  }

  function hydrate(): void {
    const stored = readStored(key, now())
    const list = dropStale(stored)
    // 首页永远在第 1 位；stored 里若缺失则补上
    const hasHome = list.some((item) => item.path === home.path)
    tabs.value = hasHome ? list : [home, ...list]
    const latest = [...tabs.value].sort((a, b) => b.lastActiveAt - a.lastActiveAt)[0]
    active.value = latest?.path ?? home.path
  }

  function open(path: string, title: string, query?: Readonly<Record<string, string>>): void {
    const stamp = now()
    const existing = tabs.value.find((item) => item.path === path)
    if (existing) {
      tabs.value = tabs.value.map((item) =>
        item.path === path
          ? {
              ...item,
              title: item.pinned ? item.title : title || item.title,
              query: query ? normalizeQuery(query) : item.query,
              lastActiveAt: stamp
            }
          : item
      )
      active.value = path
      persist()
      return
    }
    const next: TabItem = {
      path,
      title,
      query: normalizeQuery(query),
      lastActiveAt: stamp
    }
    let list = [...tabs.value, next]
    if (list.length > TABS_MAX) {
      // 替换最久未激活的（固定页签不参与淘汰）
      const victim = list
        .filter((item) => !item.pinned)
        .sort((a, b) => a.lastActiveAt - b.lastActiveAt)[0]
      if (victim) list = list.filter((item) => item.path !== victim.path)
    }
    tabs.value = list
    active.value = path
    persist()
  }

  function close(path: string): string | null {
    const target = tabs.value.find((item) => item.path === path)
    if (!target || target.pinned) return active.value
    const index = tabs.value.findIndex((item) => item.path === path)
    const remaining = tabs.value.filter((item) => item.path !== path)
    tabs.value = remaining
    persist()
    // 关闭后激活右邻 → 左邻 → 首页
    const next = remaining[index] ?? remaining[index - 1] ?? remaining[0] ?? null
    active.value = next ? next.path : null
    return active.value
  }

  function closeOthers(path: string): void {
    tabs.value = tabs.value.filter((item) => item.pinned || item.path === path)
    active.value = path
    persist()
  }

  function closeRight(path: string): void {
    const index = tabs.value.findIndex((item) => item.path === path)
    if (index < 0) return
    tabs.value = tabs.value.filter((item, current) => current <= index || item.pinned)
    active.value = path
    persist()
  }

  function syncQuery(path: string, query: Readonly<Record<string, string>>): void {
    const next = normalizeQuery(query)
    let changed = false
    const list = tabs.value.map((item) => {
      if (item.path !== path) return item
      if (JSON.stringify(item.query) === JSON.stringify(next)) return item
      changed = true
      return { ...item, query: next }
    })
    if (changed) {
      tabs.value = list
      persist()
    }
  }

  function touch(path: string): void {
    active.value = path
    const stamp = now()
    const list = tabs.value.map((item) =>
      item.path === path ? { ...item, lastActiveAt: stamp } : item
    )
    tabs.value = list
    persist()
  }

  return {
    tabs,
    active,
    count: computed(() => tabs.value.length),
    open,
    close,
    closeOthers,
    closeRight,
    syncQuery,
    touch,
    hydrate
  }
}

/** 清空激活标记（会话切换时用）。 */
export function resetTabStore(store: TabStoreApi, homePath: string): void {
  store.closeOthers(homePath)
  store.active.value = homePath
}
