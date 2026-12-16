import type { LocationQuery, RouteLocationNormalized, RouteLocationRaw } from 'vue-router'

/**
 * 返回语义与列表快照（规范 §5.4、§10.4）。
 *
 * 核心约束：**`from` 必须是 query 参数**，不能只存内存/history.state——
 * 刷新页面后返回按钮仍要可用（规范把"刷新后不可用"列为缺陷）。
 */

/** 来源页 key：`list` / `palette` / `external` / 具体页面 key。 */
export type NavOriginKey = 'list' | 'palette' | 'external' | (string & {})

export interface NavOrigin {
  /** 来源页 key。 */
  readonly from: string
  /** 来源页完整路径（含 query 时的兜底）。 */
  readonly fromPath: string
  /** 来源页名，用于「← 返回 XXX」文案。 */
  readonly fromTitle: string
}

/** 列表快照：筛选条件 + 页码 + 滚动位置。 */
export interface ListSnapshot {
  readonly query: Readonly<Record<string, string>>
  readonly page: number
  readonly pageSize: number
  readonly scrollTop: number
  readonly savedAt: number
}

const SNAPSHOT_TTL_MS = 30 * 60 * 1000
const SNAPSHOT_PREFIX = 'pos-web:list-snapshot:'

function firstString(value: LocationQuery[string] | undefined): string {
  if (typeof value === 'string') return value
  if (Array.isArray(value) && typeof value[0] === 'string') return value[0]
  return ''
}

/** 从当前路由读取来路；无 `from` 时返回 null（此时不渲染返回按钮）。 */
export function readOrigin(route: RouteLocationNormalized): NavOrigin | null {
  const from = firstString(route.query['from'])
  if (!from) return null
  return {
    from,
    fromPath: firstString(route.query['from_path']) || '/',
    fromTitle: firstString(route.query['from_title']) || '上级页面'
  }
}

/** 把来路写进目标 URL：返回按钮所需的一切都在 URL 里。 */
export function withOrigin(target: string, origin: NavOrigin): RouteLocationRaw {
  const [path, rawQuery = ''] = target.split('?')
  const query: Record<string, string> = {}
  for (const pair of rawQuery.split('&')) {
    if (!pair) continue
    const [key, value = ''] = pair.split('=')
    if (key) query[decodeURIComponent(key)] = decodeURIComponent(value)
  }
  return {
    path: path ?? target,
    query: {
      ...query,
      from: origin.from,
      from_path: origin.fromPath,
      from_title: origin.fromTitle
    }
  }
}

/**
 * 返回目标。
 *
 * 无来路时返回 `fallback`（通常是该端首页），**绝不**用 `router.back()`：
 * 浏览器后退会触发重新取数，且可能退到别的站点。
 */
export function backTarget(origin: NavOrigin | null, fallback: string): RouteLocationRaw {
  if (!origin) return { path: fallback }
  if (origin.from === 'external') return { path: fallback }
  return { path: origin.fromPath || fallback }
}

/** 返回按钮文案：`← 返回商户列表`，不用光秃秃的"返回"。 */
export function backLabel(origin: NavOrigin | null): string {
  if (!origin) return ''
  return `返回${origin.fromTitle}`
}

function storageKey(path: string): string {
  return `${SNAPSHOT_PREFIX}${path.split('?')[0]}`
}

export function saveListSnapshot(path: string, snapshot: Omit<ListSnapshot, 'savedAt'>): void {
  try {
    const value: ListSnapshot = { ...snapshot, savedAt: Date.now() }
    globalThis.sessionStorage?.setItem(storageKey(path), JSON.stringify(value))
  } catch {
    /* 存储不可用：只影响"回来时还原筛选"，不报错 */
  }
}

export function takeListSnapshot(path: string, ttlMs = SNAPSHOT_TTL_MS): ListSnapshot | null {
  try {
    const raw = globalThis.sessionStorage?.getItem(storageKey(path))
    if (!raw) return null
    const parsed = JSON.parse(raw) as ListSnapshot
    if (!parsed || typeof parsed.savedAt !== 'number') return null
    if (Date.now() - parsed.savedAt > ttlMs) return null
    return parsed
  } catch {
    return null
  }
}

export function clearListSnapshot(path: string): void {
  try {
    globalThis.sessionStorage?.removeItem(storageKey(path))
  } catch {
    /* 同上 */
  }
}

/** 查询参数对象 → 稳定的字符串（用于 watch 比较，避免对象引用变化触发重复取数）。 */
export function querySignature(query: Readonly<Record<string, unknown>>): string {
  return Object.keys(query)
    .sort()
    .map((key) => `${key}=${String(query[key] ?? '')}`)
    .join('&')
}
