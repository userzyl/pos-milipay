import { describe, expect, it } from 'vitest'
import { createPermissionChecker, visibleMenuSections } from '@pos-web/access'
import { appConfig } from './app-config'

/**
 * 服务商端菜单收敛（第二轮 R1）。
 *
 * P-SP-12/13/15/16 的整页数据源后端无端点，页面已收敛为归因缺口说明；
 * 菜单统一为 ready:false 禁用态（与 op/dm/mch 口径一致），杜绝 §18.2 L3515
 * 「点了报错」。这些页仍保留路由组件，可直接输 URL 查看缺口说明——本测试
 * 只锁菜单态，不触碰路由生成。
 */
const allPermissions = [
  'sp.home.read',
  'sp.trial.read',
  'sp.merchant.read',
  'sp.source.read',
  'sp.route.view',
  'sp.source.alloc',
  'sp.qualification.read',
  'sp.merchant.deactivate',
  'sp.profit.read',
  'sp.settlement.read',
  'sp.invoice.read',
  'sp.rate.read',
  'sp.agent.read',
  'sp.staff.read',
  'sp.channelauth.read'
]

function flatItems() {
  const checker = createPermissionChecker(allPermissions)
  return visibleMenuSections(appConfig.menu, checker, 'SERVICE_PROVIDER').flatMap((s) => s.items)
}

describe('服务商端菜单收敛（R1）', () => {
  it('四个整页缺口菜单为禁用态且提示“即将开放”', () => {
    const items = flatItems()
    for (const key of ['source-alloc', 'qualifications', 'staff', 'channel-auth']) {
      const item = items.find((i) => i.key === key)
      expect(item, `${key} 应在菜单中`).toBeDefined()
      expect(item!.disabled, `${key} 应禁用`).toBe(true)
      expect(item!.statusText, `${key} 应提示即将开放`).toBe('即将开放')
    }
  })

  it('部分可用的 P-SP-11 停用申请与 P-SP-14 费率保持可点击', () => {
    const items = flatItems()
    for (const key of ['deactivate', 'rate']) {
      const item = items.find((i) => i.key === key)
      expect(item, `${key} 应在菜单中`).toBeDefined()
      expect(item!.disabled, `${key} 不应禁用`).toBe(false)
      expect(item!.statusText, `${key} 不应有即将开放提示`).toBeUndefined()
    }
  })

  it('禁用态不改变权限裁剪：无权限的缺口菜单直接不出现', () => {
    const checker = createPermissionChecker([])
    const items = visibleMenuSections(appConfig.menu, checker, 'SERVICE_PROVIDER').flatMap(
      (s) => s.items
    )
    expect(items.length).toBe(0)
  })
})
