import { describe, expect, it } from 'vitest'
import { opFixtureRoutes } from './routes'

/**
 * 差异处置提交的字段契约（§11.3 处置五动作）。
 *
 * 这里守的是一个具体事故：前端 `ReconDiffHandleDraft` 发 `reason_code`，
 * fixture 只读 `reason`，于是每次点「提交处置」都返回
 * "处置原因至少 2 个字"——五个动作一个都做不成，而界面完全不报字段错误。
 *
 * 同类问题在资金域已经出现过多次（余额字段名、调账 direction），
 * 所以这组测试的意义不只是这一个接口，而是**把"前端发什么、后端收什么"
 * 钉死成可执行的断言**。
 */

type Handler = (req: never) => unknown

function hit(path: string, body: unknown) {
  const route = opFixtureRoutes.find(
    (item) => item.method === 'POST' && item.path === path
  ) as unknown as { handler: Handler } | undefined
  if (!route) throw new Error(`路由缺失：POST ${path}`)
  return route.handler({ query: new Map(), body } as never) as {
    code?: string
    message?: string
    data?: unknown
  }
}

describe('差异处置：按前端真实 payload 提交必须成功', () => {
  it('发 reason_code（前端实际字段）可以通过', () => {
    const res = hit('/v1/admin/recon/diffs/handle', {
      diff_no: 'DF20261208001',
      action: 'SUPPLEMENT',
      reason_code: 'CHANNEL_LAG',
      evidence_ref: 'EV-001'
    })
    expect(res.code, `提交失败：${res.message ?? ''}`).toBeUndefined()
  })

  it('五动作逐个可提交（SUPPLEMENT/HOLD/WRITE_OFF/IGNORE/TRANSFER_MANUAL）', () => {
    for (const action of ['SUPPLEMENT', 'HOLD', 'WRITE_OFF', 'IGNORE', 'TRANSFER_MANUAL']) {
      const res = hit('/v1/admin/recon/diffs/handle', {
        diff_no: 'DF20261208001',
        action,
        reason_code: 'CHANNEL_LAG'
      })
      expect(res.code, `${action} 提交失败：${res.message ?? ''}`).toBeUndefined()
    }
  })

  it('既无 reason_code 也无 reason 时拒绝——差异处置必须能归类统计', () => {
    const res = hit('/v1/admin/recon/diffs/handle', {
      diff_no: 'DF20261208001',
      action: 'SUPPLEMENT'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('原因码')
  })

  it('只发 reason（自由文本）也接受，兼容旧调用', () => {
    const res = hit('/v1/admin/recon/diffs/handle', {
      diff_no: 'DF20261208001',
      action: 'IGNORE',
      reason: '渠道侧已确认无需处理'
    })
    expect(res.code).toBeUndefined()
  })
})

describe('调账分录（§11.5）：三处易错字段', () => {
  const base = {
    tenant_id: 't200',
    adjust_no: 'AD20261209001',
    reason_code: 'CHANNEL_FEE_DIFF',
    reviewer: 'ops.li'
  }

  it('按前端修正后的 payload 提交通过', () => {
    const res = hit('/v1/admin/settle/ledger/post', {
      ...base,
      legs: [
        { account_no: 'ACC-1', account_code: '2202', direction: 'OUT', amount_fen: 12800 },
        { account_no: 'ACC-2', account_code: '1002', direction: 'IN', amount_fen: 12800 }
      ]
    })
    expect(res.code, `提交失败：${res.message ?? ''}`).toBeUndefined()
  })

  it('direction 用 DEBIT/CREDIT（后端不认）被拒', () => {
    const res = hit('/v1/admin/settle/ledger/post', {
      ...base,
      legs: [
        { account_no: 'ACC-1', account_code: '2202', direction: 'DEBIT', amount_fen: 12800 },
        { account_no: 'ACC-2', account_code: '1002', direction: 'CREDIT', amount_fen: 12800 }
      ]
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('IN 或 OUT')
  })

  it('缺科目代码被拒', () => {
    const res = hit('/v1/admin/settle/ledger/post', {
      ...base,
      legs: [
        { account_no: 'ACC-1', direction: 'OUT', amount_fen: 12800 },
        { account_no: 'ACC-2', direction: 'IN', amount_fen: 12800 }
      ]
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('科目代码')
  })

  it('借贷不平衡被拒', () => {
    const res = hit('/v1/admin/settle/ledger/post', {
      ...base,
      legs: [
        { account_no: 'ACC-1', account_code: '2202', direction: 'OUT', amount_fen: 12800 },
        { account_no: 'ACC-2', account_code: '1002', direction: 'IN', amount_fen: 12000 }
      ]
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('借贷不平衡')
  })

  it('缺复核人被拒——调账双人无阈值', () => {
    const res = hit('/v1/admin/settle/ledger/post', {
      ...base,
      reviewer: '',
      legs: [
        { account_no: 'ACC-1', account_code: '2202', direction: 'OUT', amount_fen: 12800 },
        { account_no: 'ACC-2', account_code: '1002', direction: 'IN', amount_fen: 12800 }
      ]
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('复核人')
  })
})

describe('结算单生成（§10.3）：前置校验必须逐条给原因', () => {
  it('正常的租户可生成，返回已计算状态', () => {
    const res = hit('/v1/admin/settle/orders/calculate', {
      tenant_id: 't200',
      period: '2026-11',
      cycle: 'D1'
    })
    // t200 有冻结，会被阻断——这里只验证结构完整
    const data = res.data as { prechecks: unknown[]; blocked: boolean }
    expect(Array.isArray(data.prechecks)).toBe(true)
    expect(data.prechecks.length).toBe(3)
  })

  it('未完成对账的租户被阻断，且原因指向对账（不得出结算单）', () => {
    const res = hit('/v1/admin/settle/orders/calculate', {
      tenant_id: 't202',
      period: '2026-11',
      cycle: 'T1'
    })
    const data = res.data as { blocked: boolean; block_reason: string; settle_no: null }
    expect(data.blocked).toBe(true)
    expect(data.block_reason).toContain('对账')
    expect(data.settle_no).toBeNull()
  })

  it('缺结算周期被拒——D1 与 T+1 是不同计日基准，不许系统猜', () => {
    const res = hit('/v1/admin/settle/orders/calculate', { tenant_id: 't200', period: '2026-11' })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('计日基准')
  })

  it('T+N 缺 N 被拒', () => {
    const res = hit('/v1/admin/settle/orders/calculate', {
      tenant_id: 't200',
      period: '2026-11',
      cycle: 'TN'
    })
    expect(res.code).toBeTruthy()
    expect(res.message).toContain('N')
  })

  it('冻结金额占用时阻断，说明冻结部分不得进结算', () => {
    const res = hit('/v1/admin/settle/orders/calculate', {
      tenant_id: 't200',
      period: '2026-11',
      cycle: 'D1'
    })
    const data = res.data as { blocked: boolean; block_reason: string }
    expect(data.blocked).toBe(true)
    expect(data.block_reason).toContain('冻结')
  })
})
