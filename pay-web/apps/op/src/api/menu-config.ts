import { http } from './instance'

/**
 * 平台治理「菜单配置」接口（§3.9 / §3.11.4 / §15.3 / §18.1）。
 *
 * 约定：菜单定义只有平台可读写；角色授权只作用于本租户。页面不做本地权限推理，
 * 授权子集/互斥校验以后端拒绝为准（错误消息直接展示给管理员）。
 */
export type MenuEnd = 'op' | 'sp' | 'mch' | 'dm' | 'cs'
export type MenuType = 'DIR' | 'MENU' | 'BUTTON'

export interface MenuNode {
  readonly menu_code: string
  readonly parent_code: string | null
  readonly menu_type: MenuType
  readonly title: string
  readonly path: string | null
  readonly component: string | null
  readonly icon: string | null
  readonly sort_no: number
  readonly end: MenuEnd
  readonly permission_code: string | null
  readonly visible: boolean
  readonly keep_alive: boolean
  readonly external_link: string | null
  readonly status: string
  readonly builtin: boolean
  readonly created_at?: string | null
  readonly children: readonly MenuNode[]
}

export interface MenuDraft {
  readonly menu_code: string
  readonly parent_code?: string | null
  readonly menu_type: MenuType
  readonly title: string
  readonly path?: string | null
  readonly component?: string | null
  readonly icon?: string | null
  readonly sort_no?: number
  readonly end: MenuEnd
  readonly permission_code?: string | null
  readonly visible?: boolean
  readonly keep_alive?: boolean
  readonly external_link?: string | null
}

export interface RoleMenuResult {
  readonly role_code: string
  readonly menu_codes: readonly string[]
  readonly affected_roles: number
}

type Raw = Record<string, unknown>

function asRaw(value: unknown): Raw {
  return value !== null && typeof value === 'object' ? (value as Raw) : {}
}

function text(value: unknown): string {
  return typeof value === 'string' ? value : value == null ? '' : String(value)
}

function number(value: unknown): number {
  const parsed = typeof value === 'number' ? value : Number(value)
  return Number.isFinite(parsed) ? parsed : 0
}

function bool(value: unknown): boolean {
  return value === true || value === 1 || value === '1' || value === 'true'
}

function endOf(value: unknown): MenuEnd {
  const raw = text(value)
  return raw === 'sp' || raw === 'mch' || raw === 'dm' || raw === 'cs' ? raw : 'op'
}

function typeOf(value: unknown): MenuType {
  const raw = text(value).toUpperCase()
  return raw === 'DIR' || raw === 'BUTTON' ? raw : 'MENU'
}

/** 后端 Map（snake_case）→ 页面菜单节点；children 递归转换。 */
export function toMenuNode(value: unknown): MenuNode {
  const row = asRaw(value)
  return {
    menu_code: text(row['menu_code']),
    parent_code: text(row['parent_code']) || null,
    menu_type: typeOf(row['menu_type']),
    title: text(row['title']),
    path: text(row['path']) || null,
    component: text(row['component']) || null,
    icon: text(row['icon']) || null,
    sort_no: number(row['sort_no']),
    end: endOf(row['end']),
    permission_code: text(row['permission_code']) || null,
    visible: bool(row['visible']),
    keep_alive: bool(row['keep_alive']),
    external_link: text(row['external_link']) || null,
    status: text(row['status']) || 'ACTIVE',
    builtin: bool(row['builtin']),
    created_at: text(row['created_at']) || null,
    children: Array.isArray(row['children']) ? row['children'].map(toMenuNode) : []
  }
}

function toMenuList(value: unknown): MenuNode[] {
  const list = Array.isArray(value) ? value : asRaw(value)['list']
  return (Array.isArray(list) ? list : []).map(toMenuNode)
}

export function fetchMenuTree(end: MenuEnd): Promise<MenuNode[]> {
  return http.get<unknown>('/v1/admin/govern/menus', { end }).then(toMenuList)
}

/** 角色授权矩阵的角色来源：按租户读取（平台治理页需先指定 tenant_id，0=平台模板角色）。 */
export interface ManagedRole {
  readonly role_code: string
  readonly role_name: string
  readonly builtin: boolean
  readonly status: string
  readonly permission_count: number
  readonly account_count: number
}

export function fetchManagedRoles(tenantId: string): Promise<ManagedRole[]> {
  return http
    .get<unknown>('/v1/admin/govern/roles/managed', { tenant_id: tenantId })
    .then((data) => {
      const list = Array.isArray(data) ? data : asRaw(data)['list']
      return (Array.isArray(list) ? list : []).map((item) => {
        const row = asRaw(item)
        return {
          role_code: text(row['role_code'] ?? row['roleCode']),
          role_name: text(row['role_name'] ?? row['roleName']),
          builtin: bool(row['builtin']),
          status: text(row['status']) || 'ACTIVE',
          permission_count: number(row['permission_count'] ?? row['permissionCount']),
          account_count: number(row['account_count'] ?? row['accountCount'])
        }
      })
    })
}

export function createMenu(draft: MenuDraft, idempotencyKey: string): Promise<MenuNode> {
  return http
    .post<unknown>('/v1/admin/govern/menus', adminPayload(draft), { idempotencyKey })
    .then(toMenuNode)
}

export function updateMenu(draft: MenuDraft, idempotencyKey: string): Promise<MenuNode> {
  return http
    .post<unknown>('/v1/admin/govern/menus/edit', adminPayload(draft), { idempotencyKey })
    .then(toMenuNode)
}

export function setMenuStatus(menuCode: string, status: string): Promise<MenuNode> {
  return http
    .post<unknown>('/v1/admin/govern/menus/status', { menu_code: menuCode, status })
    .then(toMenuNode)
}

export function deleteMenu(menuCode: string, idempotencyKey: string): Promise<void> {
  return http
    .post<unknown>('/v1/admin/govern/menus/delete', { menu_code: menuCode }, { idempotencyKey })
    .then(() => undefined)
}

export function sortMenus(items: readonly { menu_code: string; sort_no: number }[]): Promise<void> {
  return http.post<void>('/v1/admin/govern/menus/sort', { items })
}

export function fetchRoleMenuCodes(roleCode: string, tenantId?: string): Promise<string[]> {
  return http
    .get<unknown>(`/v1/admin/govern/roles/${encodeURIComponent(roleCode)}/menus`, {
      tenant_id: tenantId || undefined
    })
    .then((data) => (Array.isArray(data) ? data.map((item) => text(item)) : []))
}

export function saveRoleMenuCodes(
  roleCode: string,
  menuCodes: readonly string[],
  idempotencyKey: string,
  tenantId?: string
): Promise<RoleMenuResult> {
  return http
    .post<unknown>(
      `/v1/admin/govern/roles/${encodeURIComponent(roleCode)}/menus`,
      { tenant_id: tenantId || undefined, menu_codes: menuCodes },
      { idempotencyKey }
    )
    .then((data) => {
      const row = asRaw(data)
      return {
        role_code: text(row['role_code']) || roleCode,
        menu_codes: Array.isArray(row['menu_codes'])
          ? row['menu_codes'].map((item) => text(item))
          : [],
        affected_roles: number(row['affected_roles'])
      }
    })
}

function adminPayload(draft: MenuDraft): Record<string, unknown> {
  return {
    menu_code: draft.menu_code.trim(),
    parent_code: draft.parent_code || null,
    menu_type: draft.menu_type,
    title: draft.title.trim(),
    path: draft.path?.trim() || null,
    component: draft.component?.trim() || null,
    icon: draft.icon?.trim() || null,
    sort_no: draft.sort_no ?? 0,
    end: draft.end,
    permission_code: draft.permission_code?.trim() || null,
    visible: draft.visible !== false,
    keep_alive: draft.keep_alive === true,
    external_link: draft.external_link?.trim() || null
  }
}
