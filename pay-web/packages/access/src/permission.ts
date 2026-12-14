import type { DataScope } from '@pos-web/shared'

/** 权限判定器：菜单、路由、按钮、列、字段五处共用同一个实例（F11 §4.4）。 */
export interface PermissionChecker {
  can(permission: string): boolean
  canAny(permissions: readonly string[]): boolean
  canAll(permissions: readonly string[]): boolean
}

/**
 * 由 `/me` 的 permissions 构建判定器。
 * 空列表与空权限串一律拒绝；不提供“默认放行”分支（F10 §12 #9）。
 */
export function createPermissionChecker(permissions: readonly string[]): PermissionChecker {
  const granted = new Set(permissions.filter((permission) => permission.length > 0))
  return {
    can: (permission) => permission.length > 0 && granted.has(permission),
    canAny: (items) => items.some((item) => item.length > 0 && granted.has(item)),
    canAll: (items) => items.length > 0 && items.every((item) => granted.has(item))
  }
}

/**
 * 数据域判定是精确匹配，不做层级继承（06 §1.1）：
 * 服务商不因“平台更大”而可看平台数据，反之亦然。
 */
export function canAccessDataScope(
  current: DataScope | null | undefined,
  allowed: readonly DataScope[] | null | undefined
): boolean {
  if (!current || !allowed || allowed.length === 0) {
    return false
  }
  return allowed.includes(current)
}
