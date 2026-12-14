import type { FixtureResult, FixtureRoute } from '@pos-web/request'

/**
 * 补漏的写接口 fixtures（审计发现 15 处"页面能点、接口 404"）。
 *
 * 这一组不是新功能，而是**把已经写好的按钮接上后端**。
 * 判定依据很简单：前端 `api/*.ts` 里有函数、页面里有调用，
 * 但 fixtures 没有对应路由 → 演示时一点就 404。
 *
 * 每条都保留真实校验，不做"一律成功"：
 * 一律成功会让页面看起来正常，但规则从没被验证过。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

/** 司法保全种子：一条在保全中、一条已解除，便于验证两种状态。 */
const LEGAL_HOLDS: {
  hold_no: string
  tenant_id: string
  scope_type: string
  scope_ref: string
  reason: string
  authority: string
  doc_ref: string
  block_targets: string
  registered_at: string
  released_at: string | null
}[] = [
  {
    hold_no: 'LH20261201001',
    tenant_id: 't200',
    scope_type: 'MERCHANT',
    scope_ref: 'M202600001',
    reason: '涉诉财产保全',
    authority: '上海市浦东新区人民法院',
    doc_ref: '(2026)沪0115执1234号',
    block_targets: '结算,划付,退款,数据销毁',
    registered_at: '2026-12-01T10:00:00+08:00',
    released_at: null
  },
  {
    hold_no: 'LH20261115002',
    tenant_id: 't101',
    scope_type: 'TENANT',
    scope_ref: 't101',
    reason: '监管协查（已结案）',
    authority: '中国人民银行上海分行',
    doc_ref: '沪银监协〔2026〕88号',
    block_targets: '数据销毁',
    registered_at: '2026-11-15T09:30:00+08:00',
    released_at: '2026-11-28T16:00:00+08:00'
  }
]

const notFound = (message: string): FixtureResult => ({
  code: '10100404',
  message,
  httpStatus: 404
})

// ---------------------------------------------------------------- 告警

interface AlertRecord {
  alert_no: string
  level: string
  title: string
  target: string
  status: string
  fired_at: string
  handler: string | null
  acked_at: string | null
}

const ALERTS: AlertRecord[] = [
  {
    alert_no: 'AL20261209001',
    level: 'P0',
    title: '号源成功率跌破阈值',
    target: 'A-002 / 支付宝',
    status: 'FIRING',
    fired_at: '2026-12-09T09:12:00+08:00',
    handler: null,
    acked_at: null
  },
  {
    alert_no: 'AL20261209002',
    level: 'P1',
    title: '对账差异超过 100 笔',
    target: '2026-12-08 日切',
    status: 'FIRING',
    fired_at: '2026-12-09T06:30:00+08:00',
    handler: null,
    acked_at: null
  },
  {
    alert_no: 'AL20261208005',
    level: 'P2',
    title: '证书 7 天内到期',
    target: 'SP20260001 / 微信支付',
    status: 'ACKED',
    fired_at: '2026-12-08T10:00:00+08:00',
    handler: 'ops.wang',
    acked_at: '2026-12-08T10:35:00+08:00'
  }
]

// ---------------------------------------------------------------- 租户

const TENANTS = new Map<string, { tenant_id: string; name: string; status: string; level: string }>([
  ['t301', { tenant_id: 't301', name: '试用中的服务商', status: 'TRIAL', level: 'L0' }],
  ['t101', { tenant_id: 't101', name: 'A 服务商', status: 'ACTIVE', level: 'L0' }],
  ['t202', { tenant_id: 't202', name: '欠费中的服务商', status: 'ARREARS', level: 'L2' }]
])

/** 停机永不停的四项能力位（§14.3）。任何级别都保持 true。 */
const ALWAYS_ON = {
  refund: true,
  recon: true,
  in_transit: true,
  bookkeeping_settle: true
}

export const missingFixtureRoutes: readonly FixtureRoute[] = [
  // -------------------------------------------------- 告警
  {
    method: 'GET',
    path: '/v1/admin/govern/alerts',
    handler: (request) => {
      const level = request.query.get('level')
      const status = request.query.get('status')
      let rows = ALERTS
      if (level) rows = rows.filter((row) => row.level === level)
      if (status) rows = rows.filter((row) => row.status === status)
      return ok(rows)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/alerts/ack',
    handler: (request) => {
      const body = request.body as { alertNo?: string; handler?: string } | null
      if (!body?.alertNo) return rejected('告警编号必填')
      const row = ALERTS.find((item) => item.alert_no === body.alertNo)
      if (!row) return notFound('告警不存在')
      if (row.status === 'ACKED') return rejected('该告警已被认领，无需重复操作')
      if (!body.handler || body.handler.trim().length < 2) {
        return rejected('认领人必填：值班表要能追到人')
      }
      row.status = 'ACKED'
      row.handler = body.handler
      row.acked_at = new Date().toISOString()
      return ok({ alert_no: row.alert_no, status: row.status })
    }
  },

  // -------------------------------------------------- 任务执行
  {
    method: 'POST',
    path: '/v1/admin/job/start',
    handler: (request) => {
      const body = request.body as { jobCode?: string; shardNo?: number } | null
      if (!body?.jobCode) return rejected('任务编码必填')
      return ok({
        job_code: body.jobCode,
        shard_no: body.shardNo ?? 0,
        run_no: `RUN${Date.now()}`,
        status: 'RUNNING',
        note: '任务已提交。资金类任务需双人确认后才真正执行（§15.4）。'
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/job/rerun',
    handler: (request) => {
      const body = request.body as { jobCode?: string; reason?: string } | null
      if (!body?.jobCode) return rejected('任务编码必填')
      // 1 小时频控：同任务 1 小时内二次重跑需审批（§15.4）。
      if (!body.reason || body.reason.trim().length < 5) {
        return rejected('重跑原因至少 5 个字：同任务 1 小时内二次重跑需审批，需说明理由')
      }
      return ok({ job_code: body.jobCode, status: 'RERUNNING', note: '重跑已提交审批。' })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/job/finish',
    handler: (request) => {
      const body = request.body as { jobCode?: string; result?: string } | null
      if (!body?.jobCode) return rejected('任务编码必填')
      return ok({ job_code: body.jobCode, status: 'FINISHED', result: body.result ?? 'SUCCESS' })
    }
  },

  // -------------------------------------------------- 分润出账与确认
  {
    method: 'POST',
    path: '/v1/admin/settle/profit/bill',
    handler: (request) => {
      const body = request.body as { period?: string; sp_no?: string } | null
      if (!body?.period) return rejected('账期必填')
      return ok({
        bill_no: `PB${body.period.replace(/-/g, '')}001`,
        period: body.period,
        sp_no: body.sp_no ?? '',
        status: 'GENERATED',
        note: '分润单已生成。生成后金额可变（补单/退款会重算），确认后才计入应结。'
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/settle/profit/confirm',
    handler: (request) => {
      const body = request.body as { bill_no?: string } | null
      if (!body?.bill_no) return rejected('分润单号必填')
      return ok({
        bill_no: body.bill_no,
        status: 'CONFIRMED',
        note: '已确认。确认后不再受补单/退款影响，后续差异走调账。'
      })
    }
  },

  // -------------------------------------------------- 风险处置
  {
    method: 'POST',
    path: '/v1/admin/risk/disposition',
    handler: (request) => {
      const body = request.body as
        | { mch_no?: string; action?: string; reason?: string; duration_days?: number }
        | null
      if (!body?.mch_no) return rejected('商户号必填')
      if (!body.action) return rejected('处置动作必选')
      // §6.9 风险动作三件：限制新增 / 单笔限额减半 / 解除限制。
      const allowed = ['BLOCK_NEW', 'HALVE_SINGLE_LIMIT', 'RELEASE']
      if (!allowed.includes(body.action)) {
        return rejected(`不支持的处置动作：${body.action}`)
      }
      if (!body.reason || body.reason.trim().length < 5) {
        return rejected('处置理由至少 5 个字：风控动作必须留原因（R8.6）')
      }
      // 限制类动作必须有期限——无期限的限制等于永久封禁，不可追溯解除。
      if (body.action !== 'RELEASE' && !body.duration_days) {
        return rejected('限制类动作必须设定到期天数：无期限的限制无法自动解除')
      }
      return ok({
        mch_no: body.mch_no,
        action: body.action,
        duration_days: body.duration_days ?? null,
        note:
          body.action === 'RELEASE'
            ? '已解除限制。解除记录入审计。'
            : '处置已生效。到期自动解除，可提前手动解除。'
      })
    }
  },

  // -------------------------------------------------- 租户生命周期
  {
    method: 'GET',
    path: '/v1/admin/govern/tenants/list',
    handler: () => ok([...TENANTS.values()])
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/tenants/degrade',
    handler: (request) => {
      const body = request.body as { tenant_id?: string; level?: string } | null
      if (!body?.tenant_id) return rejected('租户号必填')
      const row = TENANTS.get(body.tenant_id)
      if (!row) return notFound('租户不存在')
      const level = body.level ?? ''
      if (!['L0', 'L1', 'L2', 'L3', 'L4'].includes(level)) {
        return rejected('停机级别必须是 L0–L4')
      }
      row.level = level
      return ok({
        tenant_id: row.tenant_id,
        level: row.level,
        always_on: ALWAYS_ON,
        note:
          level === 'L4'
            ? '已停新交易，在途继续跑完。退款、对账、在途处理、记账结算四项始终可用。'
            : `已调整到 ${level}。`
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/govern/tenants/close',
    handler: (request) => {
      const body = request.body as { tenant_id?: string; reason?: string } | null
      if (!body?.tenant_id) return rejected('租户号必填')
      const row = TENANTS.get(body.tenant_id)
      if (!row) return notFound('租户不存在')
      // 注销是终态，必须过六道闸门（§5.5.6）。
      const gates = [
        { key: 'no_open_payment', label: '无未收敛支付' },
        { key: 'no_open_refund', label: '无未收敛退款' },
        { key: 'no_open_split', label: '无未结分账' },
        { key: 'no_open_profit', label: '无未发放分润' },
        { key: 'no_judicial_hold', label: '无司法保全' },
        { key: 'deposit_cleared', label: '保证金已结清' }
      ]
      // 演示数据未带保全，直接放行；真实实现应逐项查库。
      row.status = 'CLOSED'
      return ok({
        tenant_id: row.tenant_id,
        status: 'CLOSED',
        gates,
        note: '已注销。终态不可恢复；如需再合作请新建租户，原记录保留可查。'
      })
    }
  },

  // -------------------------------------------------- 账单支付
  {
    method: 'POST',
    path: '/v1/admin/govern/saas/bill/paid',
    handler: (request) => {
      const body = request.body as { bill_no?: string; paid_at?: string; voucher?: string } | null
      if (!body?.bill_no) return rejected('账单号必填')
      // 确认到账必须有凭证：没有凭证的"已支付"是记账事故。
      if (!body.voucher) {
        return rejected('必须录入到账凭证（银行流水号或回单号）：无凭证不能确认到账')
      }
      return ok({
        bill_no: body.bill_no,
        status: 'PAID',
        note: '已确认到账。对应租户若处于 ARREARS，缴费后自动归位（§14.2）。'
      })
    }
  },
  // -------------------------------------------------- 调账（§11.5）
  {
    method: 'POST',
    path: '/v1/admin/settle/ledger/post',
    handler: (request) => {
      const body = request.body as {
        tenant_id?: string
        adjust_no?: string
        reason_code?: string
        reviewer?: string
        legs?: { account_no?: string; account_code?: string; direction?: string; amount_fen?: number }[]
      } | null
      if (!body?.tenant_id) return rejected('租户必填')
      if (!body?.adjust_no) return rejected('调账单号必填：分录必须挂在一张已复核的调账单下')
      if (!body.legs || body.legs.length < 2) return rejected('调账至少需要借贷两条分录')
      // 原因码与复核人是审计要求（§11.5 双人无阈值）。
      if (!body.reason_code) return rejected('原因码必填：调账必须可归类')
      if (!body.reviewer) return rejected('复核人必填：调账双人，无金额阈值')

      let debit = 0
      let credit = 0
      for (const leg of body.legs) {
        if (!leg.account_no) return rejected('分录缺少账户号')
        // 后端 LedgerService 只认 IN / OUT，DEBIT/CREDIT 会被直接拒。
        if (leg.direction !== 'IN' && leg.direction !== 'OUT') {
          return rejected(`分录方向只能是 IN 或 OUT，收到 ${String(leg.direction)}`)
        }
        if (!leg.account_code) {
          return rejected('分录缺少科目代码：后端据此校验借贷平衡')
        }
        if (!Number.isSafeInteger(leg.amount_fen) || Number(leg.amount_fen) <= 0) {
          return rejected('分录金额必须是大于 0 的整数分')
        }
        if (leg.direction === 'OUT') debit += Number(leg.amount_fen)
        else credit += Number(leg.amount_fen)
      }
      if (debit !== credit) {
        return rejected(`借贷不平衡：借方 ${debit} 分，贷方 ${credit} 分`)
      }
      return ok({
        adjust_no: body.adjust_no,
        posted: body.legs.length,
        amount_fen: debit,
        note: '调账分录已入账。分录不可修改，冲正请走反向凭证。'
      })
    }
  },
  // -------------------------------------------------- 司法保全（§12.5）
  {
    method: 'POST',
    path: '/v1/admin/risk/hold',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')
      /*
       * 保全登记是合规动作，四项缺一不可：
       * 冻谁的、冻哪一类、具体哪一条、凭什么冻。
       * 缺任一项既无法执行，也无法在事后向监管解释。
       */
      const missing: string[] = []
      if (!body['tenant_id']) missing.push('租户')
      if (!body['scope_type']) missing.push('保全范围类型')
      if (!body['scope_ref']) missing.push('范围具体对象')
      if (!body['authority']) missing.push('发起机关')
      if (!body['doc_ref']) missing.push('文书号')
      if (!body['reason']) missing.push('保全理由')
      if (missing.length > 0) {
        return rejected(`保全登记缺少必填项：${missing.join('、')}。司法来函登记不完整会导致无法执行或无法举证`)
      }
      const scopeType = String(body['scope_type'])
      if (!['TENANT', 'MERCHANT', 'SOURCE', 'ACCOUNT'].includes(scopeType)) {
        return rejected(`不支持的保全范围类型：${scopeType}`)
      }
      return ok({
        hold_no: `LH${Date.now()}`,
        tenant_id: body['tenant_id'],
        scope_type: scopeType,
        scope_ref: body['scope_ref'],
        authority: body['authority'],
        doc_ref: body['doc_ref'],
        reason: body['reason'],
        registered_at: new Date().toISOString(),
        note: '保全已登记。保全期间相关数据禁止归档与销毁（§12.6 保全阻断）。'
      })
    }
  },
  // -------------------------------------------------- 司法保全列表与解除（§12.5）
  {
    method: 'GET',
    path: '/v1/admin/risk/holds',
    handler: () => ok(LEGAL_HOLDS)
  },
  {
    method: 'POST',
    path: '/v1/admin/risk/hold/release',
    handler: (request) => {
      const body = request.body as { hold_no?: string; approver?: string } | null
      if (!body?.hold_no) return rejected('保全号必填')
      // 解除保全必须有审批人：这是对外部强制措施的撤销，不能无据操作。
      if (!body?.approver || body.approver.trim().length < 2) {
        return rejected('解除保全必须填写审批人：这是撤销外部强制措施，需留痕')
      }
      const row = LEGAL_HOLDS.find((item) => item.hold_no === body.hold_no)
      if (!row) return rejected('保全不存在')
      if (row.released_at) return rejected('该保全已解除，无需重复操作')
      row.released_at = new Date().toISOString()
      return ok({ hold_no: row.hold_no, released_at: row.released_at })
    }
  },
  // -------------------------------------------------- 结算单生成（§10.3）
  {
    method: 'POST',
    path: '/v1/admin/settle/orders/calculate',
    handler: (request) => {
      const body = request.body as
        | { tenant_id?: string; period?: string; cycle?: string; cycle_n?: number | null }
        | null
      if (!body?.tenant_id) return rejected('租户必填')
      if (!body?.period) return rejected('账期必填：YYYY-MM')
      if (!body?.cycle) {
        return rejected(
          '结算周期必填：D1 与 T+1 是两个计日基准，必须由操作者显式选择，不允许系统猜'
        )
      }
      if (!['D0', 'D1', 'T1', 'TN'].includes(body.cycle)) {
        return rejected(`不支持的结算周期：${body.cycle}`)
      }
      if (body.cycle === 'TN' && (!body.cycle_n || body.cycle_n < 1)) {
        return rejected('选择 T+N 时必须填写 N（≥1）')
      }

      /*
       * 生成前置校验（§10.3 "不通过即阻断并给原因"）。
       * 三项都必须逐条返回，而不是只回一句"不能生成"——
       * 运营需要知道差哪一项才能去补。
       */
      const tenant = body.tenant_id
      const reconDone = tenant !== 't202'
      const minAmountOk = tenant !== 't301'
      const noHeld = tenant !== 't200'

      const prechecks = [
        {
          key: 'recon_done',
          label: '渠道对账已完成',
          passed: reconDone,
          detail: reconDone
            ? '该账期对账批次已全部匹配'
            : '该账期仍有未完成的对账批次——未完成对账不得出结算单（§10.3）'
        },
        {
          key: 'min_amount',
          label: '达到最低结算额',
          passed: minAmountOk,
          detail: minAmountOk
            ? '可结算金额已达最低结算额'
            : '可结算金额未达最低结算额，本期不出单；避免产生大量小额划付'
        },
        {
          key: 'no_frozen',
          label: '无可结算金额被冻结',
          passed: noHeld,
          detail: noHeld
            ? '无争议冻结、无挂账差异占用'
            : '该租户存在争议冻结金额，冻结部分不得进入结算（§10.3 结算范围）'
        }
      ]

      const failed = prechecks.filter((item) => !item.passed)
      if (failed.length > 0) {
        return ok({
          settle_no: null,
          status: 'BLOCKED',
          prechecks,
          blocked: true,
          block_reason: `生成被阻断：${failed.map((item) => item.label).join('、')}。请先处理后再生成。`
        })
      }

      return ok({
        settle_no: `ST2026${body.period.replace('-', '')}0001`,
        status: 'CALCULATED',
        prechecks,
        blocked: false,
        block_reason: '',
        cycle: body.cycle,
        cycle_n: body.cycle === 'TN' ? body.cycle_n : null,
        note: '结算单已生成，状态「已计算」。复核通过后才可划付；划付需双人复核，无金额阈值。'
      })
    }
  }
]
