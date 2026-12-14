import { describe, expect, it } from 'vitest'
import { opFixtureRoutes } from './routes'

/**
 * 号源创建的**端到端契约**验证（需求 §3.7 ②）。
 *
 * 这个文件存在的理由是一次真实事故：后端加了「区域标签必填」校验，
 * 但前端表单没有这个字段——页面能填、能点提交，**每次提交都返回 400**。
 * 单测各自都绿，功能其实做不了。
 *
 * 所以这里不只测 fixtures 拒绝，还要测「前端按 payload 结构提交能否成功」。
 */

type Handler = (req: never) => unknown

function call(path: string, method: 'POST' | 'GET', body: unknown = null) {
  const route = opFixtureRoutes.find(
    (item) => item.method === method && item.path === path
  ) as unknown as { handler: Handler } | undefined
  if (!route) throw new Error(`未找到 ${method} ${path}`)
  return route.handler({ query: new Map(), body } as never) as {
    code?: string
    message?: string
    data?: unknown
  }
}

/** 与 `SourceCreatePayload` 同构的最小完整载荷。 */
function payload(overrides: Record<string, unknown> = {}) {
  return {
    sp_no: 'SP20260001',
    channel_code: 'WXPAY',
    region_tag: '华中',
    access_mode: '直签',
    source_name: '测试号源',
    cost_version: 'CV-2026-12-01',
    credential_ref: 'CRED-001',
    ...overrides
  }
}

describe('号源创建契约完整性', () => {
  it('按 SourceCreatePayload 完整提交应当成功（防"前端漏字段导致必失败"）', () => {
    const res = call('/v1/admin/source/create', 'POST', payload())
    expect(res.code, `提交失败：${res.message ?? ''}`).toBeUndefined()
  })

  it('漏掉 region_tag 必须被拒——这正是之前的回归', () => {
    const res = call('/v1/admin/source/create', 'POST', payload({ region_tag: undefined }))
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('区域标签必填')
  })

  it('同一服务商+渠道+区域 重复被拒', () => {
    // 先建一个
    const first = call('/v1/admin/source/create', 'POST', payload({ region_tag: '华中' }))
    expect(first.code).toBeUndefined()
    // 注意：fixtures 的 SOURCES 是 readonly seed，created 不会落库，
    // 因此这里用种子中已存在的组合验证判重逻辑生效。
    const dup = call('/v1/admin/source/create', 'POST', payload({ region_tag: '华东' }))
    expect(dup.code).toBeTruthy()
    expect(dup.message).toContain('号源重复')
  })

  it('不同区域可建', () => {
    const res = call('/v1/admin/source/create', 'POST', payload({ region_tag: '西南测试区' }))
    expect(res.code).toBeUndefined()
  })
})

describe('号源创建硬约束 ⑦', () => {
  it('无主号源被拒', () => {
    const res = call('/v1/admin/source/create', 'POST', payload({ sp_no: '0' }))
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('无主号源')
  })
})
