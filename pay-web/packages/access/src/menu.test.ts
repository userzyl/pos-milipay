import { describe, expect, it } from 'vitest'
import { createPermissionChecker } from './permission'
import {
  activeMenuAncestors,
  activeMenuKeys,
  isMenuActive,
  resolveCrumbs,
  loadServerMenus,
  serverMenuSections,
  visibleMenuSections,
  type ConsoleMenuSection,
  type VisibleMenuSection,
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

/**
 * 面包屑与激活态（三级重构回归）。
 *
 * 这三条都是实测复现过的缺陷，不是假设：
 * ① 旧 `findTrail` 给 `walk` 的初始 trail 传 `[]`，导致一级分组名丢失，
 *    深层页只剩「二级 / 三级」两段；
 * ② 分组段没有 path，整条面包屑会变成纯死文字（实测 0/3 可点）；
 * ③ 父页面与其 `?tab=` 子入口 path 相同，逐项判断会同时点亮两项。
 */
describe('面包屑与激活态', () => {
  const threeLevel: readonly VisibleMenuSection[] = [
    {
      key: 'channel',
      label: '渠道与号源',
      single: false,
      items: [
        {
          key: 'channel-group',
          label: '渠道',
          disabled: false,
          children: [
            {
              key: 'P-OP-01',
              label: '渠道列表',
              path: '/admin/channel/channels',
              disabled: false,
              children: [
                {
                  key: 'tab-capability',
                  label: '能力矩阵',
                  path: '/admin/channel/channels',
                  matchQuery: { tab: 'capability' },
                  disabled: false
                }
              ]
            },
            {
              key: 'P-OP-20',
              label: '进件台账',
              path: '/admin/channel/mappings',
              disabled: false
            }
          ]
        }
      ]
    }
  ]

  it('深层页面包屑包含一级 → 二级 → 三级三段', () => {
    const crumbs = resolveCrumbs(threeLevel, '/admin/channel/channels', {}, '兜底')
    expect(crumbs.map((c) => c.label)).toEqual(['渠道与号源', '渠道', '渠道列表'])
  })

  /**
   * 面包屑可点规则（**用户裁决优先于规范 §5.6**）：
   *   - 一级 / 二级分组段**可点**，落点为其子树第一个可直接跳转的叶子；
   *   - 末段（当前页）**不可点**，带 `aria-current="page"`。
   * 产品要求"面包屑每段可点"，因为用户点它的心理预期是"回到上一层"。
   */
  it('面包屑分组段可点（落点为子树首个叶子），末段为当前页不可点', () => {
    const crumbs = resolveCrumbs(threeLevel, '/admin/channel/channels', {}, '兜底')
    expect(crumbs.map((item) => item.label)).toEqual(['渠道与号源', '渠道', '渠道列表'])
    expect(crumbs[0]?.path).toBe('/admin/channel/channels')
    expect(crumbs[1]?.path).toBe('/admin/channel/channels')
    expect(crumbs[crumbs.length - 1]?.path).toBeUndefined()
  })

  it('父页面与其 ?tab= 子入口不同时高亮', () => {
    const keys = activeMenuKeys(threeLevel, '/admin/channel/channels', { tab: 'capability' })
    expect(keys.has('tab-capability')).toBe(true)
    expect(keys.has('P-OP-01')).toBe(false)
  })

  it('无 query 时命中父页面而不是子入口', () => {
    const keys = activeMenuKeys(threeLevel, '/admin/channel/channels', {})
    expect(keys.has('P-OP-01')).toBe(true)
    expect(keys.has('tab-capability')).toBe(false)
  })

  it('激活 key 集合包含一级 section，供一级高亮使用', () => {
    const keys = activeMenuKeys(threeLevel, '/admin/channel/channels', {})
    expect(keys.has('channel')).toBe(true)
  })
})

/**
 * V7 三级导航回归（规范 §10.12）。
 *
 * 三个缺陷都是实测复现过的，不是推测：
 *   1. 面包屑少一级 —— `walk()` 初始 trail 传 `[]`，section.label 没进去；
 *   2. 父页面与页签子入口双亮 —— `isMenuActive()` 的普通页面分支未判断 query；
 *   3. `activeMenuKeys` 不含 section key —— 一级高亮会漏。
 */
describe('V7 三级导航回归', () => {
  const threeLevel: readonly ConsoleMenuSection[] = [
    {
      key: 'channel',
      label: '渠道与号源',
      items: [
        {
          key: 'channel-manage',
          label: '渠道',
          children: [
            {
              key: 'p-op-01',
              label: '渠道列表',
              path: '/admin/channel/channels',
              permission: 'channel.channel.read'
            },
            {
              key: 'channel-capability',
              label: '能力矩阵',
              path: '/admin/channel/channels?tab=capability',
              kind: 'tab',
              parentPageId: 'P-OP-01',
              matchQuery: { tab: 'capability' },
              permission: 'channel.capability.read'
            }
          ]
        }
      ]
    }
  ]

  const allPerms = ['channel.channel.read', 'channel.capability.read']

  function visible(path?: string) {
    const source = path
      ? threeLevel
      : threeLevel
    return visibleMenuSections(source, createPermissionChecker(allPerms), 'PLATFORM')
  }

  it('面包屑三级各一段，分组段可点、末段不可点', () => {
    const crumbs = resolveCrumbs(visible(), '/admin/channel/channels')

    expect(crumbs.map((item) => item.label)).toEqual(['渠道与号源', '渠道', '渠道列表'])
    // 一级与二级分组可点，落点为子树首个叶子（产品裁决：每段可点）
    expect(crumbs[0]?.path).toBe('/admin/channel/channels')
    expect(crumbs[1]?.path).toBe('/admin/channel/channels')
    // 末段是当前页，不可点
    expect(crumbs[2]?.path).toBeUndefined()
  })

  it('带 ?tab= 时父页面项与页签子入口不同时高亮', () => {
    const keys = activeMenuKeys(visible(), '/admin/channel/channels', { tab: 'capability' })

    // 只点亮最具体的那个叶子 + 一级 section
    expect([...keys]).toContain('channel-capability')
    expect([...keys]).not.toContain('p-op-01')
    expect([...keys]).toContain('channel')
    // 中间分组不点亮（它只需要展开）
    expect([...keys]).not.toContain('channel-manage')
    // 展开集合才包含全部祖先
    const open = activeMenuAncestors(visible(), '/admin/channel/channels', { tab: 'capability' })
    expect([...open]).toContain('channel-manage')
  })

  it('无 query 时命中父页面本身', () => {
    const keys = activeMenuKeys(visible(), '/admin/channel/channels', {})

    expect([...keys]).toContain('p-op-01')
    expect([...keys]).not.toContain('channel-capability')
    expect([...keys]).toContain('channel')
  })

  it('isMenuActive：带 matchQuery 的叶子要求 query 全部命中', () => {
    const menus = visible()
    const tab = menus[0]?.items[0]?.children?.[1]
    const page = menus[0]?.items[0]?.children?.[0]
    expect(tab?.key).toBe('channel-capability')
    expect(page?.key).toBe('p-op-01')

    expect(isMenuActive(tab!, '/admin/channel/channels', { tab: 'capability' })).toBe(true)
    expect(isMenuActive(tab!, '/admin/channel/channels', { tab: 'other' })).toBe(false)
    expect(isMenuActive(tab!, '/admin/channel/channels', {})).toBe(false)
    expect(isMenuActive(page!, '/admin/channel/channels', {})).toBe(true)
  })

  it('hidden 项不渲染；ready:false 项保留但禁用', () => {
    const sections: readonly ConsoleMenuSection[] = [
      {
        key: 'sec',
        label: '分组',
        items: [
          { key: 'a', label: '隐藏项', path: '/a', hidden: true },
          { key: 'b', label: '即将开放', path: '/b', ready: false },
          { key: 'c', label: '正常', path: '/c', ready: true }
        ]
      }
    ]
    const result = visibleMenuSections(sections, createPermissionChecker([]), 'PLATFORM')
    const keys = result[0]?.items.map((item) => item.key)

    expect(keys).toEqual(['b', 'c'])
    expect(result[0]?.items[0]?.disabled).toBe(true)
    expect(result[0]?.items[0]?.statusText).toBe('即将开放')
  })
})
