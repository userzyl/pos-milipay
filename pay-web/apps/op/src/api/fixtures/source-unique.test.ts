import { describe, expect, it } from 'vitest'
import { opFixtureRoutes } from './routes'

/**
 * 号源创建的三条硬约束（需求 §3.7 ② ⑦）。
 *
 * 为什么单测这一层：号源唯一性如果只写在文档里，现实中的表现是
 * "同一服务商在同一渠道的同一区域建出两个号源"，交易被随机分到其中一个，
 * **事后再也无法按区域对平**。而且这个错误不会报错，只会体现在对账差异里。
 */

type FixtureHandler = (req: never) => unknown

function createSource(body: unknown): { code?: string; message?: string } {
  const route = opFixtureRoutes.find(
    (item) => item.method === 'POST' && item.path === '/v1/admin/source/create'
  ) as unknown as { handler: FixtureHandler } | undefined
  if (!route) throw new Error('未找到号源创建路由')
  return route.handler({ query: new Map(), body } as never) as {
    code?: string
    message?: string
  }
}

describe('号源创建：硬约束 ⑦ 不允许无主号源', () => {
  it('缺服务商被拒', () => {
    const res = createSource({ channel_code: 'WXPAY', source_name: '测试号源', region_tag: '西南' })
    expect(res.code).toBeTruthy()
  })

  it('服务商标识为 0 被拒（0 是直连哨兵，不是有效服务商）', () => {
    const res = createSource({
      sp_no: '0',
      channel_code: 'WXPAY',
      source_name: '测试号源',
      region_tag: '西南'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('无主号源')
  })
})

describe('号源创建：硬约束 ② 唯一性 = 服务商 + 渠道 + 区域标签', () => {
  it('缺区域标签被拒，且说明为什么不能省', () => {
    const res = createSource({
      sp_no: 'SP20260001',
      channel_code: 'ALIPAY',
      source_name: '测试号源'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('区域标签必填')
    // 说明里必须讲清后果，否则下一个人还会想省掉它
    expect(res.message).toContain('税务归属')
  })

  it('同一服务商 + 同一渠道 + 同一区域 → 拒绝', () => {
    const res = createSource({
      sp_no: 'SP20260001',
      channel_code: 'WXPAY',
      source_name: '重复号源',
      region_tag: '华东'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('号源重复')
  })

  it('同一服务商 + 同一渠道 + 不同区域 → 允许（这正是区域标签存在的意义）', () => {
    const res = createSource({
      sp_no: 'SP20260001',
      channel_code: 'WXPAY',
      source_name: '西北区号源',
      region_tag: '西北'
    })
    expect(res.code).toBeUndefined()
  })
})
