import { describe, expect, it } from 'vitest'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'
import { ALL_OP_PERMISSIONS } from './routes'
import { appConfig } from '../../app-config'

/**
 * 权限码一致性门禁：`ALL_OP_PERMISSIONS`（fixtures 的"后端"权限集）
 * 必须覆盖 `app-config` 菜单与路由里用到的**每一个**权限码。
 *
 * ## 为什么必须有这条断言（这是一个反复发生的真实缺陷）
 *
 * fixtures 充当后端。菜单/路由声明了某个权限码，但 fixtures 的权限集里没有它时：
 *   - `auth.can(code)` 恒为 false →
 *   - 路由守卫判定"无权访问" → **跳 404，页面完全打不开**。
 *
 * 而它**不会**报错、不会警告，`vue-tsc` 也干净。表现就是"功能做了但打不开"，
 * 比报错更难排查（因为没有任何错误信息）。
 *
 * 同一个坑已经踩过三次：
 *   1. `gov.actas.apply` / `gov.actas.approve`（代操作页 404）
 *   2. `gov.alert.read`（告警与工单页 404）
 *   3. `gov.audit.log.channelread`（渠道交互 / 回调 / 查单 3 个日志页 404）
 *
 * 所以把它变成断言：新增权限码时，两处必须同时登记，否则这里直接红。
 * 这条测试比"再多修一次"有价值得多 —— 它把"人记得同步"换成了"机器必须同步"。
 */

/** 从菜单树收集所有 `permission` 声明。 */
function menuPermissions(): Array<{ code: string; where: string }> {
  const out: Array<{ code: string; where: string }> = []
  interface Node {
    label?: string
    permission?: string
    children?: readonly Node[]
  }
  const walk = (items: readonly Node[], prefix: string): void => {
    for (const item of items) {
      const where = `${prefix}${item.label ?? '?'}`
      if (item.permission) out.push({ code: item.permission, where })
      if (item.children?.length) walk(item.children, `${where} / `)
    }
  }
  for (const group of appConfig.menu) walk(group.items as readonly Node[], `${group.label} / `)
  return out
}

describe('权限码一致性（fixtures 必须与菜单/路由同步）', () => {
  const declared = new Set(ALL_OP_PERMISSIONS)

  it('菜单里声明的每个权限码都在 ALL_OP_PERMISSIONS 中', () => {
    const missing = menuPermissions().filter((item) => !declared.has(item.code))
    const detail = missing.map((item) => `${item.code}（${item.where}）`).join('; ')
    expect(missing, `以下权限码未登记进 ALL_OP_PERMISSIONS，会导致对应页面被守卫判 404：${detail}`).toEqual(
      []
    )
  })

  it('路由 meta.permission 也必须在 ALL_OP_PERMISSIONS 中', () => {
    /*
     * 路由与菜单是两套声明。只查菜单会漏掉"路由有、菜单没有"的情况
     * （如旧路径兼容路由、`extraRoutes`）。
     */
    const missing: string[] = []
    for (const route of appConfig.routes) {
      const permission = route.meta?.permission
      if (typeof permission === 'string' && !declared.has(permission)) {
        missing.push(`${permission}（${route.path}）`)
      }
    }
    expect(missing, `以下路由权限码未登记：${missing.join('; ')}`).toEqual([])
  })

  it('handwritten 路由（apps/op/src/router/index.ts）里出现的权限码也已登记', () => {
    /*
     * 端内的手写路由不来自 appConfig，是独立文件。
     * 直接读源码文本，比 import 整个 router（会连带拉起所有页面组件）更轻且够用。
     */
    const source = readFileSync(
      resolve(process.cwd(), 'src/router/index.ts'),
      'utf8'
    )
    const codes = [...source.matchAll(/permission:\s*'([^']+)'/g)]
      .map((match) => match[1] ?? '')
      .filter((code) => code.length > 0)
    const missing = [...new Set(codes)].filter((code) => !declared.has(code))
    expect(missing, `手写路由里未登记的权限码：${missing.join('; ')}`).toEqual([])
  })
})
