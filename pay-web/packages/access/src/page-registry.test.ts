import { describe, expect, it } from 'vitest'
import { defineComponent, h } from 'vue'
import { PERMISSION_CODES, isKnownPermission } from '@pos-web/shared'
import {
  PAGE_REGISTRY,
  PAGE_REGISTRY_BY_ID,
  createPageRoutes,
  pagesForEnd,
  isArchivedPage,
  type PageEnd
} from './page-registry'

const Stub = defineComponent({ render: () => h('div') })

describe('page registry freeze', () => {
  it('80 页、四端数量 39/16/16/9、pageId 与路由唯一', () => {
    // 43 基础页
    // + 26 新增业务页（P-OP-17..28 / P-SP-11..16 / P-MC-13..16 / P-DM-06..09）
    // + 6 财务拆分页（P-OP-29..34，见 docs/ux/财务页签拆分落地单）
    // + 5 收银台页 = 80。收银台按裁决归入 op 构建归属（见 registry 注释），故 op 含收银台。
    expect(PAGE_REGISTRY).toHaveLength(80)
    expect(PAGE_REGISTRY_BY_ID.size).toBe(80)
    expect(new Set(PAGE_REGISTRY.map((entry) => entry.pageId)).size).toBe(80)
    expect(new Set(PAGE_REGISTRY.map((entry) => entry.path)).size).toBe(80)

    const counts = PAGE_REGISTRY.reduce<Record<PageEnd, number>>(
      (result, entry) => ({ ...result, [entry.end]: result[entry.end] + 1 }),
      { op: 0, sp: 0, mch: 0, dm: 0 }
    )
    expect(counts).toEqual({ op: 39, sp: 16, mch: 16, dm: 9 })
  })

  it('收银台 5 页归入 op 构建归属，路径均在 /cashier/，且全部 archived', () => {
    const cashier = PAGE_REGISTRY.filter((entry) => entry.pageId.startsWith('P-CS-'))
    expect(cashier).toHaveLength(5)
    for (const entry of cashier) {
      // `PAGE_REGISTRY` 是 as const，`notes` 是可选字段，需显式收窄。
      const notes: string = 'notes' in entry ? entry.notes : ''
      // 不新增第 5 个 PageEnd：F10 §1.1「10 = 4端+4包+2工具」是分母硬约束。
      expect(entry.end).toBe('op')
      expect(entry.path.startsWith('/cashier/')).toBe(true)
      // 收银台不是第五端：notes 必须显式声明其无会话/无菜单的定位。
      expect(notes).toContain('收银台')
      // 用户指示不做收银台：注册数据保留供审计，但标记 archived 不进消费链。
      expect(isArchivedPage(entry)).toBe(true)
    }
  })

  it('archived 页保留注册，但不生成任何端路由（收银台 5 页 + P-MC-16）', () => {
    const archived = PAGE_REGISTRY.filter((entry) => isArchivedPage(entry))
    expect(archived.map((entry) => entry.pageId).sort()).toEqual([
      'P-CS-01',
      'P-CS-02',
      'P-CS-03',
      'P-CS-04',
      'P-CS-05',
      'P-MC-16'
    ])
    // 注册数据不删：路径、权限码、历史可追溯。
    for (const entry of archived) {
      expect(PAGE_REGISTRY_BY_ID.get(entry.pageId)?.path).toBe(entry.path)
    }
    // pagesForEnd 与 createPageRoutes 都不产 archived 页 → 不会"可点击但报错"。
    for (const end of ['op', 'sp', 'mch', 'dm'] as const) {
      const pageIds = pagesForEnd(end).map((entry) => entry.pageId)
      const routeNames = createPageRoutes(end, async () => Stub).map((route) => route.name)
      for (const entry of archived) {
        expect(pageIds, `${end} 端不应消费归档页 ${entry.pageId}`).not.toContain(entry.pageId)
        expect(routeNames, `${end} 端不应为归档页 ${entry.pageId} 生成路由`).not.toContain(
          entry.pageId
        )
      }
      expect(routeNames).toHaveLength(pageIds.length)
    }
  })

  it('新增 22 页的权限码必须能在常量表解析', () => {
    const added = [
      'P-OP-17',
      'P-OP-18',
      'P-OP-19',
      'P-OP-20',
      'P-OP-21',
      'P-OP-22',
      'P-OP-23',
      'P-OP-24',
      'P-OP-25',
      'P-OP-26',
      'P-OP-27',
      'P-OP-28',
      'P-SP-11',
      'P-SP-12',
      'P-SP-13',
      'P-SP-14',
      'P-SP-15',
      'P-SP-16',
      'P-MC-13',
      'P-MC-14',
      'P-MC-15',
      'P-MC-16',
      'P-DM-06',
      'P-DM-07',
      'P-DM-08',
      'P-DM-09'
    ]
    for (const pageId of added) {
      const page = PAGE_REGISTRY_BY_ID.get(pageId)
      expect(page, `缺页 ${pageId}`).toBeTruthy()
      expect(isKnownPermission(page?.permission ?? '')).toBe(true)
    }
  })

  it('页面主码与动作码全部来自权限码常量表', () => {
    // 码表随后端 OpenAPI 快照同步（2026-12-08：336 后端码 + 2 前端沿用 = 338），
    // 因此只断言「页面用到的每个码都必须在表内」，不再钉死表的绝对长度。
    expect(PERMISSION_CODES.length).toBeGreaterThanOrEqual(250)
    for (const entry of PAGE_REGISTRY) {
      expect(isKnownPermission(entry.permission)).toBe(true)
      for (const api of entry.apis) {
        expect(isKnownPermission(api.permission)).toBe(true)
      }
    }
  })

  it('路由前缀与端一致（收银台例外：/cashier/ 但 end 为 op），API 均为 /v1 真实路径', () => {
    const prefixes: Record<PageEnd, string> = {
      op: '/admin/',
      sp: '/partner/',
      mch: '/mch/',
      dm: '/dm/'
    }
    for (const entry of PAGE_REGISTRY) {
      // 收银台归 op 构建归属但路径前缀是 /cashier/，属已知且已裁决的例外。
      const isCashier = entry.pageId.startsWith('P-CS-')
      if (isCashier) {
        expect(entry.path.startsWith('/cashier/')).toBe(true)
        continue
      }
      expect(entry.path.startsWith(prefixes[entry.end])).toBe(true)
      for (const api of entry.apis) {
        expect(api.path.startsWith('/v1/')).toBe(true)
        expect(api.method).toMatch(/^(GET|POST|PUT|PATCH|DELETE)$/)
      }
    }
  })

  it('createPageRoutes 按端注册路由并携带 pageId/权限 meta', () => {
    for (const end of ['op', 'sp', 'mch', 'dm'] as const) {
      const routes = createPageRoutes(end, async () => Stub)
      expect(routes).toHaveLength(pagesForEnd(end).length)
      for (const route of routes) {
        expect(route.meta?.pageId).toBe(route.name)
        expect(route.meta?.permission).toBeTruthy()
        expect(route.meta?.requiresAuth).toBe(true)
        expect(route.props).toMatchObject({ pageId: route.name })
      }
    }
  })

  it('P3-12 回填/接入的 8 行 API 均在注册表中', () => {
    const expected: readonly [string, string, string][] = [
      ['P-SP-05', 'POST', '/v1/partner/promoters'],
      ['P-SP-05', 'POST', '/v1/partner/promoters/status'],
      ['P-SP-05', 'GET', '/v1/partner/promoters/relations'],
      ['P-SP-09', 'GET', '/v1/partner/tickets/detail'],
      ['P-MC-03', 'GET', '/v1/mch/refunds/detail'],
      ['P-MC-11', 'GET', '/v1/mch/tickets/detail'],
      ['P-MC-12', 'POST', '/v1/mch/entity/{type}'],
      ['P-OP-06', 'GET', '/v1/admin/trade/abnormals']
    ]
    const apiRows = PAGE_REGISTRY.flatMap(
      (entry): readonly { readonly method: string; readonly path: string }[] => entry.apis
    )
    // 行数随页面补齐增长，不再钉死绝对值。
    expect(apiRows.length).toBeGreaterThanOrEqual(150)
    // 同一接口被多页复用是设计允许的（一个接口不等于一个页面）：只要求「复用是显式枚举的」，
    // 出现未登记的新复用即失败，避免误删或误加页面时无人察觉。
    const KNOWN_REUSED = new Set([
      'GET /v1/admin/mch/applyments',
      'GET /v1/admin/kyc/list',
      'POST /v1/mch/refunds',
      'GET /v1/dm/settlements',
      'GET /v1/dm/profile',
      'POST /v1/dm/profile',
      'POST /v1/pay/query'
    ])
    const duplicates = apiRows
      .map((api) => `${api.method} ${api.path}`)
      .filter((row, index, all) => all.indexOf(row) !== index)
    for (const row of new Set(duplicates)) {
      expect(KNOWN_REUSED.has(row), `未登记的接口复用：${row}`).toBe(true)
    }
    for (const [pageId, method, path] of expected) {
      const page = PAGE_REGISTRY_BY_ID.get(pageId)
      expect(page?.apis.some((api) => api.method === method && api.path === path)).toBe(true)
    }
  })

  it('P3-13 渠道/路由/分润补齐的 16 行 API 均在注册表中', () => {
    const expected: readonly [string, string, string][] = [
      ['P-OP-01', 'GET', '/v1/admin/channel/capabilities'],
      ['P-OP-01', 'POST', '/v1/admin/channel/capability'],
      ['P-OP-01', 'GET', '/v1/admin/channel/categories'],
      ['P-OP-01', 'POST', '/v1/admin/channel/category'],
      ['P-OP-01', 'GET', '/v1/admin/channel/status-map'],
      ['P-OP-01', 'POST', '/v1/admin/channel/status-map'],
      ['P-OP-01', 'GET', '/v1/admin/channel/maintain-window'],
      ['P-OP-01', 'POST', '/v1/admin/channel/maintain-window'],
      ['P-OP-05', 'GET', '/v1/admin/route/weights'],
      ['P-OP-05', 'POST', '/v1/admin/route/weight'],
      ['P-OP-05', 'GET', '/v1/admin/route/degrades'],
      ['P-OP-05', 'POST', '/v1/admin/route/degrade'],
      ['P-OP-05', 'POST', '/v1/admin/route/recover'],
      ['P-OP-05', 'POST', '/v1/admin/route/rules/status'],
      ['P-OP-13', 'POST', '/v1/admin/settle/profit/bill'],
      ['P-OP-13', 'POST', '/v1/admin/settle/profit/confirm']
    ]
    for (const [pageId, method, path] of expected) {
      const page = PAGE_REGISTRY_BY_ID.get(pageId)
      expect(page?.apis.some((api) => api.method === method && api.path === path)).toBe(true)
    }
  })

  it('旧码字段保留在 notes 中，主码不使用旧码', () => {
    const stale = [
      'trade.order.read',
      'saas.bill.read',
      'saas.renewal.read',
      'merchant.app.write',
      'merchant.store.write',
      'merchant.terminal.write',
      'merchant.staff.write',
      'merchant.agent.write',
      'sp.profile.write',
      'ticket.write',
      'trade.refund.create',
      'trade.refund.read',
      'trade.refund.write'
    ]
    for (const code of stale) {
      expect(PAGE_REGISTRY.some((entry) => entry.permission === code)).toBe(false)
    }
  })
})
