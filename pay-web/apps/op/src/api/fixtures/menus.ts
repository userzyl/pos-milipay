import type { FixtureResult, FixtureRoute } from '@pos-web/request'
import { appConfig } from '../../app-config'

/**
 * 平台治理「菜单管理」fixtures。
 *
 * 初始菜单树来自运营端 app-config；内存中支持新增 / 修改 / 启停 / 排序与角色菜单授权，
 * 让本地无后端时也能完整体验菜单管理（对齐通用后台菜单管理范式）。
 */
const ok = (data: unknown): FixtureResult => ({ data })
const notFound = (message: string): FixtureResult => ({ code: '40400001', message, httpStatus: 404 })
const rejected = (message: string): FixtureResult => ({ code: '10100002', message, httpStatus: 400 })

type MenuType = 'DIR' | 'MENU' | 'BUTTON'

interface FixtureMenu {
  menu_code: string
  parent_code: string | null
  menu_type: MenuType
  title: string
  path: string | null
  component: string | null
  icon: string | null
  sort_no: number
  end: string
  permission_code: string | null
  visible: boolean
  keep_alive: boolean
  external_link: string | null
  status: string
  builtin: boolean
  created_at: string
  children: FixtureMenu[]
}

interface RawItem {
  readonly key?: string
  readonly label?: string
  readonly path?: string
  readonly permission?: string
  readonly children?: readonly RawItem[]
}

interface RawGroup {
  readonly key?: string
  readonly label?: string
  readonly icon?: string
  readonly single?: boolean
  readonly items?: readonly RawItem[]
}

let seq = 100

function makeNode(partial: Partial<FixtureMenu> & { menu_code: string; title: string }): FixtureMenu {
  seq += 1
  return {
    parent_code: null,
    menu_type: 'MENU',
    path: null,
    component: null,
    icon: null,
    sort_no: seq,
    end: 'op',
    permission_code: null,
    visible: true,
    keep_alive: false,
    external_link: null,
    status: 'ACTIVE',
    builtin: false,
    created_at: '2026-12-01 10:00:00',
    children: [],
    ...partial
  }
}

function buildOpTree(): FixtureMenu[] {
  const groups = (appConfig.menu ?? []) as unknown as readonly RawGroup[]
  const roots: FixtureMenu[] = []
  let groupSort = 0
  for (const group of groups) {
    groupSort += 10
    const groupKey = group.key ?? `group-${groupSort}`
    const items = group.items ?? []
    if (group.single) {
      const only = items[0]
      if (!only) continue
      roots.push(
        makeNode({
          menu_code: only.key ?? groupKey,
          title: group.label ?? only.label ?? groupKey,
          menu_type: 'MENU',
          path: only.path ?? null,
          permission_code: only.permission ?? null,
          icon: group.icon ?? null,
          sort_no: groupSort,
          end: 'op',
          builtin: true
        })
      )
      continue
    }
    const children: FixtureMenu[] = []
    let childSort = 0
    for (const item of items) {
      childSort += 10
      const key = item.key ?? `${groupKey}-${childSort}`
      const nested = item.children ?? []
      const child = makeNode({
        menu_code: key,
        parent_code: groupKey,
        title: item.label ?? key,
        menu_type: nested.length > 0 ? 'DIR' : 'MENU',
        path: item.path ?? null,
        permission_code: item.permission ?? null,
        sort_no: childSort,
        end: 'op',
        builtin: true,
        children: nested.map((sub, index) =>
          makeNode({
            menu_code: sub.key ?? `${key}-${index + 1}`,
            parent_code: key,
            title: sub.label ?? sub.key ?? '',
            path: sub.path ?? null,
            permission_code: sub.permission ?? null,
            sort_no: (index + 1) * 10,
            end: 'op',
            builtin: true
          })
        )
      })
      children.push(child)
    }
    roots.push(
      makeNode({
        menu_code: groupKey,
        title: group.label ?? groupKey,
        menu_type: 'DIR',
        icon: group.icon ?? null,
        sort_no: groupSort,
        end: 'op',
        builtin: true,
        children
      })
    )
  }
  return roots
}

function simpleTree(end: string, defs: ReadonlyArray<{ code: string; title: string; path?: string; permission?: string; children?: ReadonlyArray<{ code: string; title: string; path?: string; permission?: string }> }>): FixtureMenu[] {
  let sort = 0
  return defs.map((def) => {
    sort += 10
    const node = makeNode({
      menu_code: def.code,
      title: def.title,
      menu_type: def.children?.length ? 'DIR' : 'MENU',
      path: def.path ?? null,
      permission_code: def.permission ?? null,
      sort_no: sort,
      end,
      builtin: true
    })
    node.children = (def.children ?? []).map((child, index) =>
      makeNode({
        menu_code: child.code,
        parent_code: def.code,
        title: child.title,
        path: child.path ?? null,
        permission_code: child.permission ?? null,
        sort_no: (index + 1) * 10,
        end,
        builtin: true
      })
    )
    return node
  })
}

const STORE: Record<string, FixtureMenu[]> = {
  op: buildOpTree(),
  sp: simpleTree('sp', [
    { code: 'sp-home', title: '首页', path: '/sp/', permission: 'sp.home.read' },
    {
      code: 'sp-merchant',
      title: '商户管理',
      children: [
        { code: 'sp-merchant-list', title: '商户列表', path: '/sp/merchants', permission: 'sp.merchant.read' },
        { code: 'sp-merchant-apply', title: '商户进件', path: '/sp/merchants/apply', permission: 'sp.merchant.apply' }
      ]
    },
    {
      code: 'sp-finance',
      title: '财务',
      children: [
        { code: 'sp-profit', title: '分润', path: '/sp/finance/profits', permission: 'sp.profit.read' },
        { code: 'sp-settlement', title: '结算', path: '/sp/finance/settlements', permission: 'sp.settlement.read' }
      ]
    }
  ]),
  mch: simpleTree('mch', [
    { code: 'mch-home', title: '首页', path: '/mch/', permission: 'mch.home.read' },
    {
      code: 'mch-trade',
      title: '交易与逆向',
      children: [
        { code: 'mch-trades', title: '交易订单', path: '/mch/trades', permission: 'mch.trade.read' },
        { code: 'mch-refunds', title: '退款管理', path: '/mch/refunds', permission: 'mch.refund.read' }
      ]
    }
  ]),
  dm: simpleTree('dm', [
    { code: 'dm-home', title: '首页', path: '/dm/', permission: 'dm.home.read' },
    {
      code: 'dm-trade',
      title: '交易与结算',
      children: [
        { code: 'dm-trades', title: '交易订单', path: '/dm/trades', permission: 'dm.trade.read' },
        { code: 'dm-settlements', title: '结算管理', path: '/dm/settlements', permission: 'dm.settlement.read' }
      ]
    }
  ])
}

function allNodes(nodes: readonly FixtureMenu[]): FixtureMenu[] {
  const out: FixtureMenu[] = []
  const walk = (list: readonly FixtureMenu[]): void => {
    for (const node of list) {
      out.push(node)
      walk(node.children)
    }
  }
  walk(nodes)
  return out
}

function findNode(nodes: FixtureMenu[], code: string): FixtureMenu | null {
  return allNodes(nodes).find((node) => node.menu_code === code) ?? null
}

function removeNode(nodes: FixtureMenu[], code: string): FixtureMenu | null {
  const index = nodes.findIndex((node) => node.menu_code === code)
  if (index >= 0) return nodes.splice(index, 1)[0] ?? null
  for (const node of nodes) {
    const found = removeNode(node.children, code)
    if (found) return found
  }
  return null
}

const ROLE_GRANTS = new Map<string, string[]>([['ADMIN', allNodes(STORE.op ?? []).map((node) => node.menu_code)]])

export const menuFixtureRoutes: readonly FixtureRoute[] = [
  {
    method: 'GET',
    path: '/v1/admin/govern/menus',
    handler: (request) => {
      const end = request.query.get('end') ?? 'op'
      return ok(STORE[end] ?? [])
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/menus',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body || !body['menu_code'] || !body['title']) return rejected('菜单编码与标题必填')
      const end = String(body['end'] ?? 'op')
      const list = STORE[end] ?? (STORE[end] = [])
      const code = String(body['menu_code'])
      if (findNode(list, code)) return rejected('菜单编码已存在')
      const parentCode = body['parent_code'] ? String(body['parent_code']) : null
      const node = makeNode({
        menu_code: code,
        parent_code: parentCode,
        menu_type: (body['menu_type'] as MenuType) ?? 'MENU',
        title: String(body['title']),
        path: body['path'] ? String(body['path']) : null,
        component: body['component'] ? String(body['component']) : null,
        icon: body['icon'] ? String(body['icon']) : null,
        sort_no: Number(body['sort_no'] ?? 0),
        end,
        permission_code: body['permission_code'] ? String(body['permission_code']) : null,
        visible: body['visible'] !== false,
        keep_alive: body['keep_alive'] === true,
        external_link: body['external_link'] ? String(body['external_link']) : null
      })
      if (parentCode) {
        const parent = findNode(list, parentCode)
        if (!parent) return notFound('父菜单不存在')
        parent.children.push(node)
      } else {
        list.push(node)
      }
      return ok(node)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/menus/edit',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body || !body['menu_code']) return rejected('菜单编码必填')
      const end = String(body['end'] ?? 'op')
      const list = STORE[end] ?? []
      const node = findNode(list, String(body['menu_code']))
      if (!node) return notFound('菜单不存在')
      if (node.builtin) {
        // 内置菜单允许编辑展示字段与权限码，不允许改类型/编码。
        if (body['title'] !== undefined) node.title = String(body['title'])
        if (body['path'] !== undefined) node.path = body['path'] ? String(body['path']) : null
        if (body['component'] !== undefined) node.component = body['component'] ? String(body['component']) : null
        if (body['icon'] !== undefined) node.icon = body['icon'] ? String(body['icon']) : null
        if (body['sort_no'] !== undefined) node.sort_no = Number(body['sort_no'])
        if (body['permission_code'] !== undefined) node.permission_code = body['permission_code'] ? String(body['permission_code']) : null
        if (body['visible'] !== undefined) node.visible = body['visible'] !== false
        if (body['keep_alive'] !== undefined) node.keep_alive = body['keep_alive'] === true
        if (body['external_link'] !== undefined) node.external_link = body['external_link'] ? String(body['external_link']) : null
        return ok(node)
      }
      const removed = removeNode(list, node.menu_code)
      if (removed) {
        removed.title = String(body['title'] ?? removed.title)
        removed.menu_type = (body['menu_type'] as MenuType) ?? removed.menu_type
        removed.path = body['path'] ? String(body['path']) : null
        removed.component = body['component'] ? String(body['component']) : null
        removed.icon = body['icon'] ? String(body['icon']) : null
        removed.sort_no = Number(body['sort_no'] ?? removed.sort_no)
        removed.permission_code = body['permission_code'] ? String(body['permission_code']) : null
        removed.visible = body['visible'] !== false
        removed.keep_alive = body['keep_alive'] === true
        removed.external_link = body['external_link'] ? String(body['external_link']) : null
        const parentCode = body['parent_code'] ? String(body['parent_code']) : null
        removed.parent_code = parentCode
        if (parentCode) {
          const parent = findNode(list, parentCode)
          if (parent) parent.children.push(removed)
          else list.push(removed)
        } else {
          list.push(removed)
        }
        return ok(removed)
      }
      return notFound('菜单不存在')
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/menus/status',
    handler: (request) => {
      const body = request.body as { menu_code?: string; status?: string; end?: string } | null
      if (!body?.menu_code || !body.status) return rejected('菜单编码与状态必填')
      const list = STORE[body.end ?? 'op'] ?? STORE.op ?? []
      const node = findNode(list, body.menu_code)
      if (!node) return notFound('菜单不存在')
      node.status = body.status
      return ok(node)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/menus/sort',
    handler: (request) => {
      const body = request.body as { items?: Array<{ menu_code?: string; sort_no?: number }> } | null
      if (!body?.items) return rejected('排序项不能为空')
      for (const item of body.items) {
        if (!item.menu_code) continue
        for (const end of Object.keys(STORE)) {
          const node = findNode(STORE[end] ?? [], item.menu_code)
          if (node) node.sort_no = Number(item.sort_no ?? node.sort_no)
        }
      }
      return ok(true)
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/roles/managed',
    handler: () =>
      ok([
        {
          role_code: 'ADMIN',
          role_name: '平台管理员',
          builtin: true,
          status: 'ACTIVE',
          permission_count: 20,
          account_count: 1
        }
      ])
  },
  {
    method: 'GET',
    path: '/v1/admin/govern/roles/{roleCode}/menus',
    handler: (request) => {
      const roleCode = request.pathParams['roleCode'] ?? ''
      return ok(ROLE_GRANTS.get(roleCode) ?? [])
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/menus/delete',
    handler: (request) => {
      const body = request.body as { menu_code?: string; end?: string } | null
      if (!body?.menu_code) return rejected('菜单编码必填')
      const list = STORE[body.end ?? 'op'] ?? STORE.op ?? []
      const target = findNode(list, body.menu_code)
      if (!target) return notFound('菜单不存在')
      if (target.children.length > 0) return rejected('存在子菜单，请先删除子菜单')
      removeNode(list, body.menu_code)
      for (const [role, codes] of ROLE_GRANTS.entries()) {
        ROLE_GRANTS.set(role, codes.filter((code) => code !== body.menu_code))
      }
      return ok({ menu_code: body.menu_code, deleted: true })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/roles/{roleCode}/menus',
    handler: (request) => {
      const roleCode = request.pathParams['roleCode'] ?? ''
      const body = request.body as { menu_codes?: string[] } | null
      const codes = Array.isArray(body?.menu_codes) ? body.menu_codes : []
      ROLE_GRANTS.set(roleCode, codes)
      return ok({ role_code: roleCode, menu_codes: codes, affected_roles: 1 })
    }
  }
]
