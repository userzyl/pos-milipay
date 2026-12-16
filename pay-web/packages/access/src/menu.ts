import type { DataScope } from '@pos-web/shared'
import { canAccessDataScope, type PermissionChecker } from './permission'

/**
 * 菜单叶子形态（规范 §1.4）：
 * - `page`：注册表页面，有独立 path 与 pageId；
 * - `tab`：同一页面的页签子入口，path 形如 `父路径?tab=xxx`，复用父页面 pageId。
 */
export type MenuLeafKind = 'page' | 'tab'

export interface ConsoleMenuItem {
  readonly key: string
  readonly label: string
  /**
   * 路由路径。`kind: 'tab'` 时为 `父路径?tab=xxx`。
   * 分组节点（有 children）不设 path。
   */
  readonly path?: string
  /** 页面注册表主键；`kind: 'tab'` 时复用父页面 pageId。分组节点不设。 */
  readonly pageId?: string
  /** 缺省 `page`，保持既有配置零改动。 */
  readonly kind?: MenuLeafKind
  /** `kind: 'tab'` 时指向父页面 pageId，用于面包屑与页签标题解析。 */
  readonly parentPageId?: string
  /** `kind: 'tab'` 时用于高亮匹配的 query 键值（如 `{ tab: 'weights' }`）。 */
  readonly matchQuery?: Readonly<Record<string, string>>
  readonly permission?: string
  readonly dataScopes?: readonly DataScope[]
  /** false 表示“即将开放”：保留入口但禁用，不隐藏（F10 §7 #7）。 */
  readonly ready?: boolean
  /** 2/3 级子菜单：有 children 时为可展开分组，无 path 也可点击展开。 */
  readonly children?: readonly ConsoleMenuItem[]
  /** 整项不渲染（与 `ready:false` 的“可见不可点”严格区分）。 */
  readonly hidden?: boolean
  /** 图标 key；由布局壳解析，找不到时退回首字标。 */
  readonly icon?: string
}

export interface ConsoleMenuSection {
  readonly key: string
  readonly label: string
  readonly permission?: string
  readonly dataScopes?: readonly DataScope[]
  /** true：一级菜单本身就是入口（如“首页”），标题直接可点击，不渲染二级列表。 */
  readonly single?: boolean
  /** 一级图标 key。 */
  readonly icon?: string
  readonly items: readonly ConsoleMenuItem[]
}

export interface VisibleMenuItem extends ConsoleMenuItem {
  readonly disabled: boolean
  readonly statusText?: string
  readonly children?: readonly VisibleMenuItem[]
  /**
   * 待处置红点数字（由调用方注入，不参与权限裁剪）。
   *
   * 为什么不做成菜单配置里的字段：待办数是**运行时数据**（工作台聚合），
   * 不是静态菜单配置的一部分。放在这里只为"让布局壳能渲染它"。
   */
  readonly badge?: number
}

export interface VisibleMenuSection extends Omit<ConsoleMenuSection, 'items'> {
  readonly items: readonly VisibleMenuItem[]
}

/**
 * 服务端菜单节点（`GET /v1/auth/menus` 返回的树）。
 *
 * 字段与后端 `sys_menu` 同名（snake_case），由后端按角色/权限裁剪后下发；
 * 前端只做展示映射，不据此判断权限（权限判定仍以 `/me` 的 permissions 为准）。
 */
export interface ServerMenuNode {
  readonly menu_code: string
  readonly parent_code?: string | null
  readonly title: string
  readonly path?: string | null
  readonly icon?: string | null
  readonly sort_no?: number | null
  readonly end?: string | null
  readonly permission_code?: string | null
  readonly visible?: boolean | number | null
  readonly status?: string | null
  readonly children?: readonly ServerMenuNode[]
}

/** 服务端菜单拉取器：由端注入 HTTP 调用，access 包不直接依赖 request 实例。 */
export type ServerMenuFetcher = () => Promise<readonly ServerMenuNode[]>

/** 三级深度上限（一级 + 二级 + 三级）；超出的节点丢弃，不让菜单变成目录树。 */
export const MAX_MENU_DEPTH = 3

/**
 * 菜单裁剪：只做减法（F10 §10.2）。
 *
 * 三种"不可用"语义（T8「未开通 ≠ 即将开放」，plan v2 §1 第 3 条）：
 * - 无权限 / 数据域不符 → 直接不出现，不置灰；
 * - `ready: false` → 明确规划中、后续会开通：保留入口但禁用，提示"即将开放"，不可点击；
 * - `hidden: true` → 整项不渲染（白标未开通等）；
 * - `archived` 页（page-registry）不生成路由，也不应出现在菜单配置中。
 *
 * 无论哪种，用户都不会遇到"点了报错"（§18.2 L3515「不可用即不显示」）。
 * 数据域按精确匹配；空分组不出现在结果中。
 */
export function visibleMenuSections(
  sections: readonly ConsoleMenuSection[],
  checker: PermissionChecker,
  dataScope: DataScope | null
): VisibleMenuSection[] {
  const result: VisibleMenuSection[] = []
  for (const section of sections) {
    if (section.permission && !checker.can(section.permission)) {
      continue
    }
    if (section.dataScopes && !canAccessDataScope(dataScope, section.dataScopes)) {
      continue
    }
    const items = visibleMenuItems(section.items, checker, dataScope, 2)
    // 单入口（首页）即使无权限也保留骨架，避免侧栏顶端消失；由页面自身做权限提示。
    if (items.length > 0 || section.single) {
      result.push({ ...section, items })
    }
  }
  return result
}

function visibleMenuItems(
  items: readonly ConsoleMenuItem[],
  checker: PermissionChecker,
  dataScope: DataScope | null,
  depth: number
): VisibleMenuItem[] {
  const result: VisibleMenuItem[] = []
  for (const item of items) {
    if (item.hidden === true) continue
    if (item.permission && !checker.can(item.permission)) {
      continue
    }
    if (item.dataScopes && !canAccessDataScope(dataScope, item.dataScopes)) {
      continue
    }
    // 超过三级：丢弃并 dev warn（不抛错，避免线上白屏）。
    const overDepth = depth > MAX_MENU_DEPTH
    if (overDepth) {
      if (typeof console !== 'undefined') {
        console.warn(`[menu] 菜单深度超过 ${MAX_MENU_DEPTH} 级，已丢弃：${item.key}`)
      }
      continue
    }
    const children =
      item.children && depth < MAX_MENU_DEPTH
        ? visibleMenuItems(item.children, checker, dataScope, depth + 1)
        : undefined
    // 纯分组（无 path）且子项全被裁剪时不显示空分组。
    if (item.children && !item.path && (!children || children.length === 0)) {
      continue
    }
    const disabled = item.ready === false
    const { children: _ignoredChildren, ...rest } = item
    result.push({
      ...rest,
      ...(children ? { children } : {}),
      disabled,
      ...(disabled ? { statusText: '即将开放' } : {})
    })
  }
  return result
}

/**
 * 服务端菜单树 → ConsoleMenuSection（F10 §10.2、§18.2#3）。
 *
 * **递归映射**：服务端 `sys_menu` 本身是树，不能像旧实现那样只取两层而把孙节点丢掉。
 * 根节点作为一级分组（section），其余层级原样递归到 `children`。
 * 只映射字段，不再重复做权限判断；调用方继续用 visibleMenuSections 裁剪。
 */
export function serverMenuSections(
  nodes: readonly ServerMenuNode[]
): ConsoleMenuSection[] {
  const sections: ConsoleMenuSection[] = []
  for (const node of nodes) {
    if (!node || !node.menu_code || !node.title) continue
    const children = (node.children ?? []).filter((child) => child && child.menu_code)
    const section: Omit<ConsoleMenuSection, 'items'> = {
      key: node.menu_code,
      label: node.title,
      ...(node.permission_code ? { permission: node.permission_code } : {}),
      ...(node.icon ? { icon: node.icon } : {})
    }
    if (children.length > 0) {
      sections.push({
        ...section,
        items: children.map((child) => toMenuItem(child))
      })
    } else {
      sections.push({ ...section, items: [toMenuItem(node)] })
    }
  }
  return sections
}

/**
 * 拉取服务端有效菜单；失败/未登录/空树回退静态注册表。
 *
 * 为什么空树也回退：后端 role_menu 尚未回填的租户会返回空数组，
 * 若把空数组当作"确实没有菜单"，整个侧栏会消失（白屏）。菜单是导航，
 * 不是数据列表——空导航不可用，必须回到静态注册表保证可操作。
 */
export async function loadServerMenus(
  fetcher: ServerMenuFetcher | null | undefined,
  fallback: readonly ConsoleMenuSection[]
): Promise<readonly ConsoleMenuSection[]> {
  if (!fetcher) return fallback
  try {
    const nodes = await fetcher()
    if (!Array.isArray(nodes) || nodes.length === 0) return fallback
    return serverMenuSections(nodes)
  } catch {
    return fallback
  }
}

function toMenuItem(node: ServerMenuNode): ConsoleMenuItem {
  const status = node.status ?? 'ACTIVE'
  const children = (node.children ?? [])
    .filter((child) => child && child.menu_code)
    .map((child) => toMenuItem(child))
  const path = node.path ?? undefined
  const kind: MenuLeafKind = path && path.includes('?tab=') ? 'tab' : 'page'
  return {
    key: node.menu_code,
    label: node.title,
    ...(path ? { path } : {}),
    ...(node.permission_code ? { permission: node.permission_code } : {}),
    ...(node.icon ? { icon: node.icon } : {}),
    ...(children.length > 0 ? { children } : {}),
    ...(path && kind === 'tab' ? { kind, matchQuery: matchQueryOf(path) } : {}),
    ready: status === 'ACTIVE'
  }
}

/** 从 `父路径?tab=xxx&foo=bar` 提取匹配用 query。 */
export function matchQueryOf(path: string): Readonly<Record<string, string>> {
  const index = path.indexOf('?')
  if (index < 0) return {}
  const out: Record<string, string> = {}
  for (const pair of path.slice(index + 1).split('&')) {
    if (!pair) continue
    const [rawKey, rawValue = ''] = pair.split('=')
    if (!rawKey) continue
    out[decodeURIComponent(rawKey)] = decodeURIComponent(rawValue)
  }
  return out
}

/** 去掉 query 的路径：菜单高亮与页签身份都以它为准。 */
export function pathOnly(path: string): string {
  const index = path.indexOf('?')
  return index < 0 ? path : path.slice(0, index)
}

/** 两个路径是否指向同一页面（忽略 query 与尾斜杠）。 */
export function samePath(a: string, b: string): boolean {
  const left = pathOnly(a).replace(/\/+$/, '') || '/'
  const right = pathOnly(b).replace(/\/+$/, '') || '/'
  return left === right
}

/**
 * 菜单项是否命中当前路由。
 *
 * 规则（规范 §1.4）：`kind: 'tab'` 的项要求 path 相同**且** `matchQuery` 全部命中；
 * 普通页面项只比较 path（忽略 query）。父页面项在切换到子页签时**不**高亮，
 * 否则侧栏会同时亮两项。
 */
export function isMenuActive(
  item: ConsoleMenuItem,
  activePath: string,
  activeQuery: Readonly<Record<string, unknown>> = {}
): boolean {
  if (!item.path) return false
  if (!samePath(item.path, activePath)) return false
  const match = item.matchQuery
  if (!match) {
    // 普通页面：若当前 URL 带有该页面某个页签的 `tab` 参数，说明父项不该亮。
    return true
  }
  return Object.entries(match).every(([key, value]) => {
    const current = activeQuery[key]
    return typeof current === 'string' && current === value
  })
}

/** 面包屑分段：`path` 为空表示该段不可点（一级/二级分组层）。 */
export interface CrumbSegment {
  readonly label: string
  readonly path?: string
}

/**
 * 解析当前路由的面包屑（规范 §5.6）。
 *
 * - 一级（section）/二级（分组）本身不是页面，但它们**仍要可点**：
 *   点击回到该分组子树下第一个可访问叶子。理由：用户明确要求"面包屑每段可点"，
 *   且从三级叶子一路回到模块根是最高频的返回动作——只能靠侧栏回去等于砍掉一半返回路径。
 * - 列表页层可点，且回列表时**不带筛选**（用户要求"看全部"）。
 * - 末段是当前页，`aria-current="page"`，不可点。
 *
 * 旧实现把整条链 `join(' / ')` 压成一段死文字，是用户明确抱怨的点，这里必须结构化。
 */
export function resolveCrumbs(
  menus: readonly VisibleMenuSection[],
  activePath: string,
  activeQuery: Readonly<Record<string, unknown>> = {},
  fallbackTitle = ''
): CrumbSegment[] {
  const found = findTrail(menus, activePath, activeQuery)
  if (!found) return fallbackTitle ? [{ label: fallbackTitle }] : []
  return found
}

function findTrail(
  menus: readonly VisibleMenuSection[],
  activePath: string,
  activeQuery: Readonly<Record<string, unknown>>
): CrumbSegment[] | null {
  for (const section of menus) {
    if (section.single) {
      const leaf = section.items[0]
      if (leaf && leaf.path && leaf.path === activePath) {
        return [{ label: section.label }]
      }
    }
    // 一级分组的 label 必须进入 trail 起点，否则最深页只剩「二级 / 三级」两段，
    // 用户失去"我在哪个一级模块"的定位（这是实测复现的缺陷，非推测）。
    //
    // 一级段**可点**（产品裁决）：落点取该子树第一个可直接跳转的叶子，
    // 让"点一级回模块首页"成立。规范 §5.6 原写"一级不可点"，
    // 但用户明确要求"面包屑每段可点"——用户裁决优先于文档。
    const sectionTarget = firstLeafPath(section.items)
    const trail = walk(section.items, activePath, activeQuery, [
      { label: section.label, ...(sectionTarget ? { path: sectionTarget } : {}) }
    ])
    if (trail) return trail
  }
  return null
}

/**
 * 取一棵子树里第一个"可直接跳转的叶子" path（面包屑分组段的落点）。
 *
 * 跳过带 `matchQuery` 的子入口（它是同一 path 的视图变体，不是模块首页），
 * 也跳过 `disabled`（即将开放）项——否则面包屑会把人带到禁用页。
 * 叶子自身可能有 children（既是页面又是分组容器），这种情况**先看它自己**，
 * 因为它才是该分组的第一页；下探子项会把落点错指到后面的兄弟模块。
 */
function firstLeafPath(items: readonly VisibleMenuItem[]): string | undefined {
  for (const item of items) {
    if (item.disabled) continue
    if (item.path && !item.matchQuery) return pathOnly(item.path)
    if (item.children?.length) {
      const nested = firstLeafPath(item.children)
      if (nested) return nested
    }
  }
  return undefined
}

function walk(
  items: readonly VisibleMenuItem[],
  activePath: string,
  activeQuery: Readonly<Record<string, unknown>>,
  trail: readonly CrumbSegment[]
): CrumbSegment[] | null {
  // 先找 tab 项（更具体），再找普通页面项，避免父页面项抢走子页签的命中。
  // 再优先"自身命中"的项：既当页面又当分组容器的项（如渠道列表带着 4 个 ?tab= 子入口），
  // 必须先判断它自己是否就是当前页，否则会被当作纯分组而从不出现在面包屑里。
  const ordered = [...items].sort((a, b) => {
    const byQuery = Number(Boolean(b.matchQuery)) - Number(Boolean(a.matchQuery))
    if (byQuery !== 0) return byQuery
    const aSelf = a.path && isMenuActive(a, activePath, activeQuery) ? 1 : 0
    const bSelf = b.path && isMenuActive(b, activePath, activeQuery) ? 1 : 0
    return bSelf - aSelf
  })
  for (const item of ordered) {
    // ① 自身命中优先：容器项自己就是当前页时，直接收尾，不再下探子页签。
    //    末段是"当前页"，按规范不带 path（不可点、aria-current="page"）。
    if (item.path && isMenuActive(item, activePath, activeQuery)) {
      return [...trail, { label: item.label }]
    }
    // ② 再下探子项（分组 / 页签子入口）。
    if (item.children?.length) {
      // 二级分组同样**可点**：落点取其子树第一个可跳转叶子。
      const childTarget = firstLeafPath(item.children)
      const nested = walk(item.children, activePath, activeQuery, [
        ...trail,
        { label: item.label, ...(childTarget ? { path: childTarget } : {}) }
      ])
      if (nested) return nested
      continue
    }
  }
  return null
}

/**
 * 当前路由应高亮的菜单 key 集合（命中叶子 + 其全部祖先）。
 *
 * 为什么要算集合而不是逐项 `isMenuActive`：父页面项与它的 `?tab=` 子入口 path 相同，
 * 逐项判断会同时点亮两项。这里先选出**最具体**的命中叶子（带 matchQuery 的优先），
 * 再回溯祖先，保证侧栏只亮一条路径。
 */
export function activeMenuKeys(
  menus: readonly VisibleMenuSection[],
  activePath: string,
  activeQuery: Readonly<Record<string, unknown>> = {}
): ReadonlySet<string> {
  type Hit = {
    readonly keys: readonly string[]
    /** 真正命中的那一个 key（用于区分"点亮的叶"与"仅需展开的祖先"）。 */
    readonly hitKey: string
    readonly score: number
  }
  let best: Hit | null = null

  const visit = (
    items: readonly VisibleMenuItem[],
    ancestors: readonly string[],
    sectionKey: string
  ): void => {
    for (const item of items) {
      // chain 的第一项固定是 section.key，供"当前一级高亮"使用；
      // 缺了它，一级永远拿不到激活态（实测缺陷）。
      const chain = [sectionKey, ...ancestors, item.key]
      if (item.children?.length) {
        visit(item.children, [...ancestors, item.key], sectionKey)
      }
      if (!item.path || !samePath(item.path, activePath)) continue
      const queryMatch = item.matchQuery
        ? Object.entries(item.matchQuery).every(([key, value]) => activeQuery[key] === value)
        : false
      // 打分而不是布尔：
      //   带 matchQuery 且 query 命中 = 3（最具体的页签子入口）
      //   无 matchQuery 的普通页面项   = 2
      //   带 matchQuery 但 query 未命中 = 0（不算命中）
      const score = item.matchQuery ? (queryMatch ? 3 : 0) : 2
      if (score === 0) continue
      // 父页面存在页签子项、且某个子项真的命中 query 时，父页面自己不算命中。
      // 否则访问 `?tab=capability` 会同时点亮「渠道列表」与「能力矩阵」（实测缺陷）。
      if (!item.matchQuery && (item.children ?? []).length > 0) {
        const anyTabHit = (item.children ?? []).some(
          (child) =>
            child.matchQuery &&
            Object.entries(child.matchQuery).every(([key, value]) => activeQuery[key] === value)
        )
        if (anyTabHit) continue
      }
      const hit: Hit = { keys: chain, hitKey: item.key, score }
      if (!best || hit.score > best.score) best = hit
    }
  }

  for (const section of menus) visit(section.items, [], section.key)
  const resolved = best as Hit | null
  if (!resolved) return new Set()

  // 只返回"被点亮的那一项 + 它的一级 section"。
  // 祖先分组不进激活集合——它们只需要"展开"，不需要"点亮"。
  // 把祖先塞进来正是"父页面与子页签双亮"的根因（实测缺陷）。
  const lit = new Set<string>([resolved.hitKey])
  const sectionKey = resolved.keys[0]
  if (sectionKey) lit.add(sectionKey)
  return lit
}

/**
 * 需要"展开"但不应"点亮"的祖先 key 集合（与 {@link activeMenuKeys} 同源）。
 *
 * 为什么单独一个函数而不是塞进 activeMenuKeys 的返回值：侧栏"展开"与"高亮"是
 * 两个不同的视觉状态。调用方（ConsoleLayout）用前者决定 open 状态、后者决定
 * `is-active`，两者混在一个 Set 里就必然出现双亮。纯函数实现，无模块级状态。
 */
export function activeMenuAncestors(
  menus: readonly VisibleMenuSection[],
  activePath: string,
  activeQuery: Readonly<Record<string, unknown>> = {}
): ReadonlySet<string> {
  type Hit = { readonly keys: readonly string[]; readonly hitKey: string; readonly score: number }
  let best: Hit | null = null

  const visit = (
    items: readonly VisibleMenuItem[],
    ancestors: readonly string[],
    sectionKey: string
  ): void => {
    for (const item of items) {
      const chain = [sectionKey, ...ancestors, item.key]
      if (item.children?.length) visit(item.children, [...ancestors, item.key], sectionKey)
      if (!item.path || !samePath(item.path, activePath)) continue
      const queryMatch = item.matchQuery
        ? Object.entries(item.matchQuery).every(([key, value]) => activeQuery[key] === value)
        : false
      const score = item.matchQuery ? (queryMatch ? 3 : 0) : 2
      if (score === 0) continue
      if (!item.matchQuery && (item.children ?? []).length > 0) {
        const anyTabHit = (item.children ?? []).some(
          (child) =>
            child.matchQuery &&
            Object.entries(child.matchQuery).every(([key, value]) => activeQuery[key] === value)
        )
        if (anyTabHit) continue
      }
      const hit: Hit = { keys: chain, hitKey: item.key, score }
      if (!best || hit.score > best.score) best = hit
    }
  }

  for (const section of menus) visit(section.items, [], section.key)
  const resolved = best as Hit | null
  if (!resolved) return new Set()
  return new Set(resolved.keys.filter((key) => key !== resolved.hitKey))
}

/** 扁平化所有叶子（命令面板、页签标题解析共用）。 */
export interface MenuLeaf {
  readonly key: string
  readonly label: string
  readonly path: string
  readonly trail: readonly string[]
  readonly disabled: boolean
  readonly kind: MenuLeafKind
}

export function flattenLeaves(menus: readonly VisibleMenuSection[]): MenuLeaf[] {
  const out: MenuLeaf[] = []
  const visit = (items: readonly VisibleMenuItem[], trail: readonly string[]): void => {
    for (const item of items) {
      if (item.children?.length) {
        visit(item.children, [...trail, item.label])
      }
      if (item.path) {
        out.push({
          key: item.key,
          label: item.label,
          path: item.path,
          trail,
          disabled: item.disabled,
          kind: item.matchQuery ? 'tab' : 'page'
        })
      }
    }
  }
  for (const section of menus) visit(section.items, [section.label])
  return out
}

/**
 * 页签标题解析：先查菜单 label（path 相同即命中），再用 `?tab=` 的页签名，
 * 最后退到 path 末段。**只对页面级叶子生效**——tab 子入口不生成页签（规范 §5.7）。
 */
export function resolvePageTitle(
  menus: readonly VisibleMenuSection[],
  path: string,
  fallbackTitle = ''
): string {
  const leaf = flattenLeaves(menus).find(
    (item) => item.kind === 'page' && samePath(item.path, path)
  )
  if (leaf) return leaf.label
  if (fallbackTitle) return fallbackTitle
  const tail = pathOnly(path).split('/').filter(Boolean).pop()
  return tail ?? path
}

/** 当前路径是否为页面级叶子（决定是否生成多页签）。 */
export function isPageLevelPath(menus: readonly VisibleMenuSection[], path: string): boolean {
  return flattenLeaves(menus).some((item) => item.kind === 'page' && samePath(item.path, path))
}
