import { describe, expect, it } from 'vitest'
import { opFixtureRoutes } from './routes'

/**
 * 「页面能点、接口 404」专项防护。
 *
 * 这一组测试的存在理由：审计发现 15 个写接口前端已写好、页面已接好，
 * 但 fixtures 没有对应路由。表现是演示时一点就 404，或者返回空让页面
 * 停在加载态——**看不出是功能没做还是后端没接**。
 *
 * 所以这里不做业务断言，只做一件事：确认路由存在且能给出明确响应。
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

/** 前端 api/*.ts 里实际调用的路径，逐个确认有 fixture 承接。 */
const WRITE_ROUTES: readonly [string, unknown][] = [
  ['/v1/admin/govern/alerts/ack', { alertNo: 'AL20261209001', handler: 'ops.li' }],
  ['/v1/admin/job/start', { jobCode: 'JOB_D0_CLEAR', shardNo: 0 }],
  ['/v1/admin/job/rerun', { jobCode: 'JOB_D0_CLEAR', reason: '上游补数后重算' }],
  ['/v1/admin/job/finish', { jobCode: 'JOB_D0_CLEAR', result: 'SUCCESS' }],
  ['/v1/admin/settle/profit/bill', { period: '2026-11', sp_no: 'SP20260001' }],
  ['/v1/admin/settle/profit/confirm', { bill_no: 'PB202611001' }],
  [
    '/v1/admin/risk/disposition',
    { mch_no: 'M202600001', action: 'BLOCK_NEW', reason: '拒付率异常', duration_days: 7 }
  ],
  ['/v1/admin/govern/tenants/degrade', { tenant_id: 't202', level: 'L3' }],
  ['/v1/admin/govern/tenants/close', { tenant_id: 't301', reason: '商户主动注销' }],
  [
    '/v1/admin/govern/saas/bill/paid',
    { bill_no: 'B202612001', paid_at: '2026-12-09', voucher: 'BK20261209001' }
  ]
]

describe('写接口不再 404', () => {
  it.each(WRITE_ROUTES)('%s 有 fixture 承接', (path, body) => {
    const res = hit('POST', path, body)
    expect(res.code, `被拒：${res.message ?? ''}`).toBeUndefined()
  })

  it('告警列表有 fixture', () => {
    const res = hit('GET', '/v1/admin/govern/alerts', null, {})
    expect(res.code).toBeUndefined()
    expect(Array.isArray(res.data)).toBe(true)
  })

  it('租户列表有 fixture', () => {
    const res = hit('GET', '/v1/admin/govern/tenants/list', null, {})
    expect(Array.isArray(res.data)).toBe(true)
  })
})

describe('日志哈希链：路径必须与 fixture 一致', () => {
  it('前端调的 chain/verify 路径存在（后端 LogQueryController:95 的真实路径）', () => {
    const route = opFixtureRoutes.find(
      (item) => item.method === 'GET' && item.path === '/v1/admin/logs/chain/verify'
    )
    expect(route, '日志链校验路由缺失，页面点「校验」会 404').toBeTruthy()
  })

  it('日志列表按类别走路径参数，categories 是字面量子段', () => {
    const categories = opFixtureRoutes.find(
      (item) => item.method === 'GET' && item.path === '/v1/admin/logs/categories'
    )
    const byCategory = opFixtureRoutes.find(
      (item) => item.method === 'GET' && item.path === '/v1/admin/logs/{category}'
    )
    expect(categories, '类别枚举端点缺失').toBeTruthy()
    expect(byCategory, '按类别检索端点缺失').toBeTruthy()
    // adapter 顺序匹配：categories 必须排在 {category} 之前，否则会被通配吃掉。
    expect(
      opFixtureRoutes.indexOf(categories!) < opFixtureRoutes.indexOf(byCategory!),
      'categories 必须排在 {category} 通配之前'
    ).toBe(true)
  })
})

describe('补漏接口保留真实校验（不一律放行）', () => {
  it('告警认领缺认领人被拒——值班表要能追到人', () => {
    const res = hit('POST', '/v1/admin/govern/alerts/ack', { alertNo: 'AL20261209002' })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('认领人')
  })

  it('任务重跑缺原因被拒——1 小时频控需审批', () => {
    const res = hit('POST', '/v1/admin/job/rerun', { jobCode: 'JOB_D0_CLEAR' })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('重跑原因')
  })

  it('风险处置限制类必须给期限——无期限等于永久封禁', () => {
    const res = hit('POST', '/v1/admin/risk/disposition', {
      mch_no: 'M202600001',
      action: 'BLOCK_NEW',
      reason: '拒付率异常'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('到期天数')
  })

  it('风险处置必须留原因（R8.6 命中留原因）', () => {
    const res = hit('POST', '/v1/admin/risk/disposition', {
      mch_no: 'M202600001',
      action: 'RELEASE'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('理由')
  })

  it('账单确认到账必须有凭证——无凭证是记账事故', () => {
    const res = hit('POST', '/v1/admin/govern/saas/bill/paid', { bill_no: 'B202612001' })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('凭证')
  })

  it('停机级别只接受 L0–L4', () => {
    const res = hit('POST', '/v1/admin/govern/tenants/degrade', {
      tenant_id: 't202',
      level: 'L9'
    })
    expect(res.code).toBeTruthy()
  })
})

describe('停机永不停四项能力位（§14.3）', () => {
  it('降到 L4 也返回四项能力位为 true——停服是能力位集合不是开关', () => {
    const res = hit('POST', '/v1/admin/govern/tenants/degrade', {
      tenant_id: 't202',
      level: 'L4'
    })
    const data = res.data as { always_on: Record<string, boolean> }
    expect(data.always_on.refund).toBe(true)
    expect(data.always_on.recon).toBe(true)
    expect(data.always_on.in_transit).toBe(true)
    expect(data.always_on.bookkeeping_settle).toBe(true)
  })
})

describe('司法保全登记（§12.5）：四项缺一不可', () => {
  const full = {
    tenant_id: 't200',
    scope_type: 'MERCHANT',
    scope_ref: 'M202600001',
    authority: '上海市浦东新区人民法院',
    doc_ref: '(2026)沪0115执1234号',
    reason: '涉诉财产保全'
  }

  it('完整登记通过', () => {
    const res = hit('POST', '/v1/admin/risk/hold', full)
    expect(res.code, `提交失败：${res.message ?? ''}`).toBeUndefined()
  })

  it('缺发起机关被拒——保全必须能追溯到执行机关', () => {
    const res = hit('POST', '/v1/admin/risk/hold', { ...full, authority: '' })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('发起机关')
  })

  it('缺保全理由被拒——事后要向监管解释为什么冻它', () => {
    const res = hit('POST', '/v1/admin/risk/hold', { ...full, reason: '' })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('保全理由')
  })

  it('缺范围具体对象被拒——只说类型不说是哪一条，范围无法落地', () => {
    const res = hit('POST', '/v1/admin/risk/hold', { ...full, scope_ref: '' })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('范围具体对象')
  })

  it('非法范围类型被拒', () => {
    const res = hit('POST', '/v1/admin/risk/hold', { ...full, scope_type: 'UNKNOWN' })
    expect(res.code).toBeTruthy()
  })
})
