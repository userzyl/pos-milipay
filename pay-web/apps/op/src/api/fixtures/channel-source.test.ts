import { describe, expect, it } from 'vitest'
import { opFixtureRoutes } from './routes'

/**
 * 渠道与号源配置面（§4.2 / §4.3 / §4.7 / §8.1）。
 *
 * 审计发现这 10 个接口在客户端全部有调用，但 fixtures 一个都没有——
 * 于是运营每打开一个页签就是 404 或空白，"渠道与号源"这块日常配置
 * 实际上一个都做不了。这组测试守两件事：
 * 1. 路由存在且返回结构正确（不再 404）；
 * 2. 关键业务约束真的会拦（三层限额、回执号、未知态可重试、五步淘汰）。
 */

type Handler = (req: never) => unknown

function hit(
  method: 'GET' | 'POST',
  path: string,
  body: unknown = null,
  query: Record<string, string> = {}
) {
  const route = opFixtureRoutes.find(
    (item) => item.method === method && item.path === path
  ) as unknown as { handler: Handler } | undefined
  if (!route) throw new Error(`路由缺失：${method} ${path}`)
  return route.handler({ query: new Map(Object.entries(query)), body } as never) as {
    code?: string
    message?: string
    data?: unknown
  }
}

describe('渠道配置面板不再 404', () => {
  it('能力矩阵返回九种场景', () => {
    const res = hit('GET', '/v1/admin/channel/capabilities', null, { channel_code: 'WXPAY' })
    const rows = res.data as unknown[]
    expect(Array.isArray(rows)).toBe(true)
    expect(rows.length).toBe(9)
  })

  it('行业类目含禁入类目', () => {
    const rows = hit('GET', '/v1/admin/channel/categories').data as {
      forbidden: number
      category_code: string
    }[]
    expect(rows.some((row) => row.forbidden === 1)).toBe(true)
  })

  it('状态码映射有未知识别', () => {
    const rows = hit('GET', '/v1/admin/channel/status-map', null, {
      channel_code: 'WXPAY'
    }).data as { platform_status: string }[]
    expect(rows.some((row) => row.platform_status === 'UNKNOWN')).toBe(true)
  })

  it('维护窗口有记录', () => {
    const rows = hit('GET', '/v1/admin/channel/maintain-window', null, {
      channel_code: 'WXPAY'
    }).data as unknown[]
    expect(rows.length).toBeGreaterThan(0)
  })
})

describe('状态码映射：未知态必须可重试', () => {
  it('未知态标不可重试会被拒——否则这笔交易再也不会被查单', () => {
    const res = hit('POST', '/v1/admin/channel/status-map', {
      channel_code: 'WXPAY',
      raw_code: 'SYSTEMERROR',
      platform_status: 'UNKNOWN',
      retryable: 0
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('可重试')
  })

  it('未知态标可重试通过', () => {
    const res = hit('POST', '/v1/admin/channel/status-map', {
      channel_code: 'WXPAY',
      raw_code: 'SYSTEMERROR',
      platform_status: 'UNKNOWN',
      retryable: 1
    })
    expect(res.code).toBeUndefined()
  })
})

describe('号源配置面板不再 404', () => {
  it('容量', () => {
    const data = hit('GET', '/v1/admin/source/capacity', null, { source_no: 'A-001' }).data as {
      single_limit: number
    }
    expect(data.single_limit).toBeGreaterThan(0)
  })

  it('场景（含未申请态）', () => {
    const rows = hit('GET', '/v1/admin/source/scenes', null, { source_no: 'A-001' }).data as {
      opened: number
    }[]
    expect(rows.some((row) => row.opened === 0)).toBe(true)
  })

  it('AppID', () => {
    expect(hit('GET', '/v1/admin/source/appids', null, { source_no: 'A-001' }).code).toBeUndefined()
  })

  it('健康看板', () => {
    const rows = hit('GET', '/v1/admin/source/health', null, { source_no: 'A-001' }).data as {
      success_rate: number
    }[]
    expect(rows[0]!.success_rate).toBeGreaterThan(90)
  })

  it('成本版本', () => {
    expect(
      hit('GET', '/v1/admin/source/cost-versions', null, { source_no: 'A-001' }).code
    ).toBeUndefined()
  })
})

describe('号源容量：三层限额取严（§4.6）', () => {
  it('单笔高于日限额被拒', () => {
    const res = hit('POST', '/v1/admin/source/capacity', {
      source_no: 'A-001',
      single_limit: 9000000,
      daily_limit: 5000000,
      monthly_limit: 500000000
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('三层取严')
  })

  it('日高于月限额被拒', () => {
    const res = hit('POST', '/v1/admin/source/capacity', {
      source_no: 'A-001',
      single_limit: 500000,
      daily_limit: 600000000,
      monthly_limit: 500000000
    })
    expect(res.code).toBeTruthy()
  })

  it('顺序正确时通过', () => {
    const res = hit('POST', '/v1/admin/source/capacity', {
      source_no: 'A-001',
      single_limit: 500000,
      daily_limit: 50000000,
      monthly_limit: 500000000
    })
    expect(res.code).toBeUndefined()
  })
})

describe('场景开通必须带回执号（§4.3）', () => {
  it('开通但无回执被拒——没有回执等于渠道没认', () => {
    const res = hit('POST', '/v1/admin/source/scene', {
      source_no: 'A-001',
      scene_code: 'H5',
      opened: 1
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('回执')
  })

  it('带回执可通过', () => {
    const res = hit('POST', '/v1/admin/source/scene', {
      source_no: 'A-001',
      scene_code: 'H5',
      opened: 1,
      receipt_no: 'RC20261209001'
    })
    expect(res.code).toBeUndefined()
  })
})

describe('五步路由决策（§8.1 顺序不可调）', () => {
  it('返回五步，每步都说明淘汰了谁与原因', () => {
    const res = hit('POST', '/v1/admin/route/decide', {
      mch_no: 'M202600001',
      scene: 'NATIVE'
    })
    const data = res.data as {
      selected: string
      steps: { step: number; name: string; eliminated: { reason: string }[] }[]
    }
    expect(data.steps).toHaveLength(5)
    expect(data.steps.map((step) => step.step)).toEqual([1, 2, 3, 4, 5])
    // 顺序固定：绑定 → 场景 → 可用性 → 限额 → 权重
    expect(data.steps[0]!.name).toContain('绑定')
    expect(data.steps[1]!.name).toContain('场景')
    expect(data.steps[4]!.name).toContain('权重')
    // 淘汰必须带原因，否则运营不知道该修什么
    const eliminated = data.steps.flatMap((step) => step.eliminated)
    expect(eliminated.length).toBeGreaterThan(0)
    for (const item of eliminated) {
      expect(item.reason.length).toBeGreaterThan(0)
    }
  })
})
