import { describe, expect, it } from 'vitest'
import { createPermissionChecker } from './permission'
import {
  loadServerMenus,
  serverMenuSections,
  visibleMenuSections,
  type ConsoleMenuSection,
  type ServerMenuNode
} from './menu'

const staticFallback: readonly ConsoleMenuSection[] = [
  {
    key: 'govern',
    label: '平台治理',
    items: [{ key: 'accounts', label: '治理中心', path: '/admin/govern', permission: 'gov.account.read' }]
  }
]

function tree(): readonly ServerMenuNode[] {
  return [
    {
      menu_code: 'op.govern',
      title: '平台治理',
      permission_code: null,
      children: [
        {
          menu_code: 'op.govern.menus',
          title: '菜单配置',
          path: '/admin/govern',
          permission_code: 'gov.menu.read',
          status: 'ACTIVE'
        },
        {
          menu_code: 'op.govern.roles',
          title: '角色',
          path: '/admin/govern',
          permission_code: 'gov.role.read',
          status: 'ACTIVE'
        }
      ]
    },
    {
      menu_code: 'op.workbench',
      title: '工作台',
      path: '/admin/',
      permission_code: null,
      status: 'ACTIVE'
    }
  ]
}

describe('server menu', () => {
  it('服务端树转 section，并按令牌权限裁剪', () => {
    const sections = serverMenuSections(tree())
    const visible = visibleMenuSections(
      sections,
      createPermissionChecker(['gov.menu.read']),
      'PLATFORM'
    )

    expect(visible.map((section) => section.key)).toEqual(['op.govern', 'op.workbench'])
    expect(visible[0]?.items.map((item) => item.key)).toEqual(['op.govern.menus'])
  })

  it('拉取失败回退静态注册表且不抛错', async () => {
    const loaded = await loadServerMenus(async () => {
      throw new Error('network down')
    }, staticFallback)

    expect(loaded).toBe(staticFallback)
  })

  it('未登录（无 fetcher）与空树都回退，避免菜单白屏', async () => {
    expect(await loadServerMenus(null, staticFallback)).toBe(staticFallback)
    expect(await loadServerMenus(async () => [], staticFallback)).toBe(staticFallback)
  })

  it('成功拉取时使用服务端菜单而非静态注册表', async () => {
    const loaded = await loadServerMenus(async () => tree(), staticFallback)

    expect(loaded).not.toBe(staticFallback)
    expect(loaded.map((section) => section.key)).toEqual(['op.govern', 'op.workbench'])
  })
})
