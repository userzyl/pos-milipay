import type { DataScope } from '@pos-web/shared'
import { canAccessDataScope, type PermissionChecker } from './permission'

export interface ConsoleMenuItem {
  readonly key: string
  readonly label: string
  readonly path?: string
  readonly permission?: string
  readonly dataScopes?: readonly DataScope[]
  /** false 表示“即将开放”：保留入口但禁用，不隐藏（F10 §7 #7）。 */
  readonly ready?: boolean
  /** 2/3 级子菜单：有 children 时为可展开分组，无 path 也可点击展开。 */
  readonly children?: readonly ConsoleMenuItem[]
}

export interface ConsoleMenuSection {
  readonly key: string
  readonly label: string
  readonly permission?: string
  readonly dataScopes?: readonly DataScope[]
  /** true：一级菜单本身就是入口（如“首页”），标题直接可点击，不渲染二级列表。 */
  readonly single?: boolean
  readonly items: readonly ConsoleMenuItem[]
}

export interface VisibleMenuItem extends ConsoleMenuItem {
  readonly disabled: boolean
  readonly statusText?: string
  readonly children?: readonly VisibleMenuItem[]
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

/**
 * 菜单裁剪：只做减法（F10 §10.2）。
 *
 * 三种"不可用"语义（T8「未开通 ≠ 即将开放」，plan v2 §1 第 3 条）：
 * - 无权限 / 数据域不符 → 直接不出现，不置灰；
 * - `ready: false` → 明确规划中、后续会开通：保留入口但禁用，提示"即将开放"，不可点击；
 * - 后端整页缺失且属 §18.1③「未闭环前不进首发菜单」→ 连入口一起从 app-config 移除；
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
    const items = visibleMenuItems(section.items, checker, dataScope)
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
  dataScope: DataScope | null
): VisibleMenuItem[] {
  const result: VisibleMenuItem[] = []
  for (const item of items) {
    if (item.permission && !checker.can(item.permission)) {
      continue
    }
    if (item.dataScopes && !canAccessDataScope(dataScope, item.dataScopes)) {
      continue
    }
    const children = item.children
      ? visibleMenuItems(item.children, checker, dataScope)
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
 * 保持两级结构：有子节点的根作为分组，无子节点的根作为单菜单分组。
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
      ...(node.permission_code ? { permission: node.permission_code } : {})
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
  return {
    key: node.menu_code,
    label: node.title,
    ...(node.path ? { path: node.path } : {}),
    ...(node.permission_code ? { permission: node.permission_code } : {}),
    ...(children.length > 0 ? { children } : {}),
    ready: status === 'ACTIVE'
  }
}

