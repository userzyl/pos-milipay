import { describe, expect, it } from 'vitest'
import { appConfig } from '../app-config'
import { flowDocOf, OP_FLOWS } from './op-flows'

/**
 * 流程图覆盖度门禁。
 *
 * 这条测试守的是业务方明确提的验收条件：**每个功能条目都要有一张图，
 * 无遗漏、无错配**。靠人眼核对 35 个页面不可靠，所以把它变成断言：
 * 菜单里每一条业务路由都必须能取到流程图，且配置里不能有多余项。
 *
 * 同时校验每张图的**内容完整性**：为什么要有、至少两步、最终达成、需求出处。
 * 少任何一项，这张图对小白就不成立——他能看完却不知道这功能要干什么。
 */

/** 从菜单里收集全部业务路由（不含登录/403 等 bare 页与首页落地页）。 */
function menuPaths(): string[] {
  const out: string[] = []
  const walk = (items: readonly { path?: string; children?: readonly unknown[] }[]): void => {
    for (const item of items) {
      if (item.path && item.path !== '/admin/') out.push(item.path)
      if (Array.isArray(item.children)) {
        walk(item.children as readonly { path?: string; children?: readonly unknown[] }[])
      }
    }
  }
  for (const group of appConfig.menu) {
    walk(group.items)
  }
  return out
}

describe('运营端流程图：覆盖度', () => {
  it('菜单里每个功能路由都有对应流程图（无遗漏）', () => {
    const missing = menuPaths().filter((path) => flowDocOf(path) === null)
    expect(missing, `以下功能页缺少业务流程图：${missing.join('、')}`).toEqual([])
  })

  it('没有多余配置（无错配到不存在的页面）', () => {
    const paths = new Set(menuPaths())
    // 建档/编辑类动作页已并入列表页，不再单独出现在菜单，但仍保留流程图与路由。
    const actionPages = new Set([
      '/admin/channel/edit',
      '/admin/channel/source-edit',
      '/admin/sp/onboard'
    ])
    const extra = Object.keys(OP_FLOWS).filter((key) => !paths.has(key) && !actionPages.has(key))
    expect(extra, `以下流程图画给了菜单里不存在的路由：${extra.join('、')}`).toEqual([])
  })

  it('菜单中的每个页面都有流程图', () => {
    const paths = menuPaths()
    expect(paths.filter((path) => Boolean(OP_FLOWS[path]))).toHaveLength(paths.length)
  })
})

describe('运营端流程图：内容完整性', () => {
  const entries = Object.entries(OP_FLOWS)

  it.each(entries)('%s 的说明完整', (path, doc) => {
    // 标题与"为什么"是小白理解功能的前提
    expect(doc.title.length, `${path} 缺标题`).toBeGreaterThan(1)
    expect(doc.why.length, `${path} 的 why 太短，讲不清这功能干什么`).toBeGreaterThan(20)

    // 至少两步，否则不构成"流程"
    expect(doc.steps.length, `${path} 步骤少于 2 步`).toBeGreaterThanOrEqual(2)

    // 最终达成是业务目标，缺了图就只是"点几下"而不是"为了什么"
    expect(doc.outcome.length, `${path} 缺最终达成`).toBeGreaterThan(10)

    // 需求出处用于核对无错配
    expect(doc.source, `${path} 缺需求章节`).toMatch(/§/)
  })

  it.each(entries)('%s 的每一步都有动作说明', (path, doc) => {
    for (const step of doc.steps) {
      expect(step.title.trim().length, `${path} 有步骤缺标题`).toBeGreaterThan(1)
      // 每步说明至少 10 字，少于这个多半是"填表"这类无信息量的占位
      expect(
        step.desc.trim().length,
        `${path} 的步骤「${step.title}」说明过短，无法让小白理解`
      ).toBeGreaterThan(10)
    }
  })

  it.each(entries)('%s 的步骤标题不重复', (path, doc) => {
    const titles = doc.steps.map((step) => step.title)
    expect(new Set(titles).size, `${path} 存在重复的步骤标题`).toBe(titles.length)
  })
})

describe('运营端流程图：面向新手的用词约束', () => {
  /**
   * 禁用一批只有内部人才懂的技术词。
   * 这类词出现在图里，小白会直接跳过这段说明——写了等于没写。
   */
  const JARGON = ['幂等', 'RPC', 'payload', '幂等键', '落库', '回写接口', 'DTO', 'SDK']

  it.each(Object.entries(OP_FLOWS))('%s 不出现内部技术术语', (path, doc) => {
    const text = [doc.title, doc.why, doc.outcome, ...doc.steps.flatMap((s) => [s.title, s.desc])]
      .join(' ')
    const found = JARGON.filter((word) => text.includes(word))
    expect(found, `${path} 出现了非技术人员看不懂的词：${found.join('、')}`).toEqual([])
  })
})
