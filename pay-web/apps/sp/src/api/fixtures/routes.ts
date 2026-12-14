import { createFixtureAdapter, matchEnum, matchKeyword, pageOf } from '@pos-web/request'
import type { FixtureResult, FixtureRoute } from '@pos-web/request'
import { formatFen } from '@pos-web/shared'
import { spOnboardFixtureRoutes } from './onboard'

/**
 * 服务商端（sp）fixtures 路由表。
 *
 * 数据域纪律（需求 §3.9 / 08 §7 #2）：**不出现渠道成本、路由规则表达式、其他服务商数据**。
 * 分润只给"应得"，不给成本构成；号源只给本服务商名下。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

const NOW = new Date('2026-12-08T17:30:00+08:00')
const daysAgo = (d: number): string => new Date(NOW.getTime() - d * 86_400_000).toISOString()
const minutesAgo = (m: number): string => new Date(NOW.getTime() - m * 60_000).toISOString()

const SP_NO = 'SP20260001'
const TENANT = 't100'

const MERCHANTS = [
  {
    mch_no: 'M202600001',
    tenant_id: 't200',
    mch_name: '张三火锅店',
    sp_no: SP_NO,
    entry_mode: 'INDIRECT',
    category_code: '5812',
    category_name: '餐饮服务',
    status: 'ACTIVE',
    risk_level: 'LOW',
    apply_no: 'AP20261120001',
    apply_step: 'DONE',
    apply_status: 'APPROVED',
    rate_bp: 38,
    rate_display: '0.38%',
    source_no: 'A-001',
    health: 'HEALTHY'
  },
  {
    mch_no: 'M202600002',
    tenant_id: 't201',
    mch_name: '李四奶茶店',
    sp_no: SP_NO,
    entry_mode: 'INDIRECT',
    category_code: '5814',
    category_name: '饮品店',
    status: 'ACTIVE',
    risk_level: 'MEDIUM',
    apply_no: 'AP20261128002',
    apply_step: 'SCENE_CHECK',
    apply_status: 'PENDING',
    rate_bp: 42,
    rate_display: '0.42%',
    source_no: 'A-002',
    health: 'WARNING'
  }
]

const SOURCES = [
  {
    source_no: 'A-001',
    channel_code: 'WXPAY',
    channel_name: '微信支付',
    source_name: 'A 公司餐饮主号源',
    owner_tenant_id: TENANT,
    status: 'EFFECTIVE',
    remain_quota_fen: 32000000,
    remain_quota_display: formatFen(32000000),
    health_score: 96,
    scene_count: 9,
    unknown_count: 2
  },
  {
    source_no: 'A-002',
    channel_code: 'WXPAY',
    channel_name: '微信支付',
    source_name: 'A 公司零售号源',
    owner_tenant_id: TENANT,
    status: 'WARNING',
    remain_quota_fen: 4200000,
    remain_quota_display: formatFen(4200000),
    health_score: 78,
    scene_count: 6,
    unknown_count: 11
  }
]

const PROFITS = [
  {
    profit_no: 'PF202612001',
    tenant_id: TENANT,
    period: '2026-12-01~2026-12-07',
    sp_no: SP_NO,
    agent_level: 1,
    base_amount: 12860000,
    base_amount_display: formatFen(12860000),
    rate_bp: 15,
    amount: 192900,
    amount_display: formatFen(192900),
    rule_version: 'RV-2026-11',
    sum_check: 1,
    status: 'CONFIRMED',
    confirmed_by: 'sp.a.admin',
    confirmed_at: daysAgo(1),
    created_at: daysAgo(2)
  },
  {
    profit_no: 'PF202612002',
    tenant_id: TENANT,
    period: '2026-12-08',
    sp_no: SP_NO,
    agent_level: 1,
    base_amount: 1842600,
    base_amount_display: formatFen(1842600),
    rate_bp: 15,
    amount: 27639,
    amount_display: formatFen(27639),
    rule_version: 'RV-2026-11',
    sum_check: 1,
    status: 'PENDING',
    confirmed_by: null,
    confirmed_at: null,
    created_at: minutesAgo(60)
  }
]

const SETTLEMENTS = [
  {
    settle_no: 'ST20261207001',
    tenant_id: TENANT,
    period: '2026-12-06',
    cycle: 'T1',
    gross: 1864200,
    gross_display: formatFen(1864200),
    fee: 7084,
    refund_amt: 12800,
    adjust_amt: 0,
    net: 1854316,
    net_display: formatFen(1854316),
    split_amount: 0,
    penalty_and_arrears: 0,
    status: 'PAID',
    created_at: daysAgo(2),
    calc_at: daysAgo(2),
    confirmed_by: 'finance.li',
    paid_at: daysAgo(1)
  }
]

const INVOICES = [
  {
    invoice_no: 'IV202611002',
    invoice_type: 'NORMAL',
    origin_invoice_no: null,
    scope: 'PROFIT',
    period: '2026-11',
    request_no: 'REQ202611002',
    amount: 1929000,
    amount_display: formatFen(1929000),
    tax_rate_bp: 600,
    tax_amount: 115740,
    buyer_name: 'A 公司（餐饮支付服务）',
    status: 'ISSUED',
    requested_at: daysAgo(15),
    issued_at: daysAgo(13),
    delivered_at: daysAgo(13),
    file_ref: 'inv/IV202611002.pdf'
  }
]

const TICKETS = [
  {
    ticket_no: 'TKS20261208001',
    ticket_type: 'MERCHANT_APPLY',
    priority: 'HIGH',
    source: 'PARTNER',
    subject: '李四奶茶店进件场景回执未到',
    status: 'PROCESSING',
    assignee: '平台运营-王',
    first_resp_at: minutesAgo(50),
    resolved_at: null,
    sla_ok: 1,
    first_resp_deadline: minutesAgo(-10)
  }
]

const AGENTS = [
  {
    agent_no: 'AG20260001',
    sp_no: SP_NO,
    parent_no: SP_NO,
    child_no: 'SP20260003',
    child_name: 'C 公司（美业连锁）',
    level: 2,
    status: 'ACTIVE',
    invite_code: 'AG7X9K',
    bound_mch_count: 1
  }
]

const PROMOTERS = [
  {
    promoter_no: 'PM20260001',
    sp_no: SP_NO,
    name: '推广员-赵',
    invite_code: 'PM3F8L',
    status: 'ACTIVE',
    joined_at: daysAgo(90),
    bound_mch_count: 2
  }
]

const AUTH_ROUTES: readonly FixtureRoute[] = [
  ...spOnboardFixtureRoutes,
  {
    method: 'POST',
    path: '/v1/auth/login',
    handler: (request) => {
      const body = request.body as
        | { tenant_code?: string; account?: string; password?: string }
        | null
      if (!body?.tenant_code || !body.account || !body.password) {
        return rejected('租户编码、账号、密码必填')
      }
      return ok({
        account_id: 'U0101',
        tenant_id: 't100',
        tenant_code: body.tenant_code,
        entry: 'PARTNER',
        roles: ['SP_ADMIN'],
        permissions: ALL_SP_PERMISSIONS,
        data_scope: 'SERVICE_PROVIDER',
        readonly: false,
        pwd_must_change: false
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/auth/refresh',
    handler: () =>
      ok({
        account_id: 'U0101',
        tenant_id: 't100',
        tenant_code: 'DEMO',
        entry: 'PARTNER',
        roles: ['SP_ADMIN'],
        permissions: ALL_SP_PERMISSIONS,
        data_scope: 'SERVICE_PROVIDER',
        readonly: false,
        pwd_must_change: false
      })
  },
  {
    method: 'POST',
    path: '/v1/auth/logout',
    handler: () => ok(null)
  },
  {
    method: 'GET',
    path: '/v1/account/me',
    handler: () =>
      ok({
        account: { id: 'U0101', name: 'A 公司管理员' },
        tenant: 't100',
        roles: ['SP_ADMIN'],
        permissions: ALL_SP_PERMISSIONS,
        data_scope: 'SERVICE_PROVIDER',
        entry: 'PARTNER',
        readonly: false,
        pwd_must_change: false
      })
  }
]

const ROUTES: readonly FixtureRoute[] = [
  {
    method: 'GET',
    path: '/v1/partner/home',
    handler: () =>
      ok({
        period: '2026-12-08',
        merchant_count: 2,
        trade_amount_fen: 1284600,
        trade_amount_display: formatFen(1284600),
        trade_count: 96,
        abnormal_pending: 3,
        profit_pending_fen: 27639,
        profit_pending_display: formatFen(27639),
        profit_pending_count: 1
      })
  },
  {
    method: 'GET',
    path: '/v1/partner/merchants',
    handler: (request) => {
      const rows = MERCHANTS.filter(
        (row) =>
          matchEnum(request.query.get('status'), row.status) &&
          matchKeyword(request.query.get('keyword'), row.mch_name, row.mch_no)
      )
      return ok(pageOf(rows, request.query))
    }
  },
  {
    method: 'GET',
    path: '/v1/partner/merchants/detail',
    handler: (request) => {
      const found = MERCHANTS.find((row) => row.mch_no === request.query.get('mch_no'))
      if (!found) return { code: '40400001', message: '商户不在你的名下', httpStatus: 404 }
      return ok({ ...found, phone_mask: '138****8801', contact: '张三' })
    }
  },
  {
    method: 'POST',
    path: '/v1/partner/merchants/apply',
    handler: (request) => {
      const body = request.body as
        | { mch_name?: string; credit_code?: string; category_code?: string }
        | null
      if (!body?.mch_name || !body.credit_code) return rejected('名称与统一社会信用代码必填')
      if (!body.category_code) return rejected('经营类目必选')
      return ok({ apply_no: 'AP202612999', step: 'CREATED', status: 'PENDING' })
    }
  },
  {
    method: 'POST',
    path: '/v1/partner/merchants/review',
    handler: (request) => {
      const body = request.body as { apply_no?: string; action?: string } | null
      if (!body?.apply_no || !body.action) return rejected('申请单号与审核动作必填')
      return ok({ apply_no: body.apply_no, status: body.action === 'APPROVE' ? 'APPROVED' : 'REJECTED' })
    }
  },
  {
    method: 'POST',
    path: '/v1/partner/merchants/change',
    handler: (request) => {
      const body = request.body as { mch_no?: string; change_type?: string; reason?: string } | null
      if (!body?.mch_no || !body.change_type) return rejected('商户与变更类型必填')
      if (!body.reason || body.reason.trim().length < 2) return rejected('变更原因至少 2 个字')
      return ok({ change_no: 'CH202612999', status: 'PENDING' })
    }
  },
  {
    method: 'GET',
    path: '/v1/partner/sources',
    handler: () => ok(SOURCES)
  },
  {
    method: 'GET',
    path: '/v1/partner/sources/detail',
    handler: (request) => {
      const found = SOURCES.find((row) => row.source_no === request.query.get('source_no'))
      return found ? ok(found) : { code: '40400001', message: '号源不存在', httpStatus: 404 }
    }
  },
  {
    method: 'POST',
    path: '/v1/partner/route-view',
    handler: (request) => {
      const body = request.body as { mch_no?: string; scene?: string } | null
      if (!body?.mch_no) return rejected('商户必填')
      // 需求 §8.4：服务商只看排序结果，看不到规则表达式、权重与成本。
      return ok({
        ok: true,
        selected_source_no: 'A-001',
        selected_channel_code: 'WXPAY',
        no_route_reason: null,
        candidates: [
          { source_no: 'A-001', channel_code: 'WXPAY', rank: 1, eliminated_at: null },
          { source_no: 'A-002', channel_code: 'WXPAY', rank: 2, eliminated_at: null }
        ],
        eliminated: [],
        elapsed_ms: 3
      })
    }
  },
  {
    method: 'GET',
    path: '/v1/partner/profile',
    handler: () =>
      ok({
        sp_no: SP_NO,
        tenant_id: TENANT,
        sp_name: 'A 公司（餐饮支付服务）',
        status: 'ACTIVE',
        agent_level: 1,
        parent_sp_no: null,
        guarantee_amount: 5000000,
        guarantee_amount_display: formatFen(5000000),
        contact_mobile_mask: '138****8801',
        credit_code: '91110105MA01AB2C3D',
        plan_name: '标准版',
        contract_no: 'HT2026-0088',
        contract_expire: '2027-06-30'
      })
  },
  {
    method: 'POST',
    path: '/v1/partner/profile',
    handler: (request) => {
      const body = request.body as { sp_name?: string } | null
      if (!body?.sp_name) return rejected('服务商名称必填')
      return ok({ sp_no: SP_NO, sp_name: body.sp_name })
    }
  },
  {
    method: 'POST',
    path: '/v1/partner/profile/submit',
    handler: () => ok({ sp_no: SP_NO, status: 'PENDING' })
  },
  {
    method: 'GET',
    path: '/v1/partner/profits',
    handler: () => ok(PROFITS)
  },
  {
    method: 'GET',
    path: '/v1/partner/profits/detail',
    handler: (request) => {
      const found = PROFITS.find((row) => row.profit_no === request.query.get('profit_no'))
      return found ? ok(found) : { code: '40400001', message: '分润单不存在', httpStatus: 404 }
    }
  },
  {
    method: 'GET',
    path: '/v1/partner/settlements',
    handler: () => ok(SETTLEMENTS)
  },
  {
    method: 'GET',
    path: '/v1/partner/settlements/detail',
    handler: (request) => {
      const found = SETTLEMENTS.find((row) => row.settle_no === request.query.get('settle_no'))
      return found ? ok(found) : { code: '40400001', message: '结算单不存在', httpStatus: 404 }
    }
  },
  {
    method: 'GET',
    path: '/v1/partner/invoices',
    handler: () => ok(INVOICES)
  },
  {
    method: 'GET',
    path: '/v1/partner/invoices/detail',
    handler: (request) => {
      const found = INVOICES.find((row) => row.invoice_no === request.query.get('invoice_no'))
      return found ? ok(found) : { code: '40400001', message: '发票不存在', httpStatus: 404 }
    }
  },
  {
    method: 'POST',
    path: '/v1/partner/invoices',
    handler: (request) => {
      const body = request.body as { period?: string; amount?: number } | null
      if (!body?.period) return rejected('账期必填')
      if (!body.amount || body.amount <= 0) return rejected('开票金额必须大于 0')
      return ok({ invoice_no: 'IV202612999', status: 'REQUESTED' })
    }
  },
  {
    method: 'GET',
    path: '/v1/partner/tickets',
    handler: (request) => ok(TICKETS.filter((row) => matchEnum(request.query.get('status'), row.status)))
  },
  {
    method: 'GET',
    path: '/v1/partner/tickets/detail',
    handler: (request) => {
      const found = TICKETS.find((row) => row.ticket_no === request.query.get('ticket_no'))
      return found ? ok(found) : { code: '40400001', message: '工单不存在', httpStatus: 404 }
    }
  },
  {
    method: 'POST',
    path: '/v1/partner/tickets',
    handler: (request) => {
      const body = request.body as { subject?: string; content?: string } | null
      if (!body?.subject) return rejected('工单主题必填')
      if (!body.content || body.content.trim().length < 5) return rejected('问题描述至少 5 个字')
      return ok({ ticket_no: 'TKS202612999', status: 'PENDING' })
    }
  },
  {
    method: 'POST',
    path: '/v1/partner/tickets/reply',
    handler: (request) => {
      const body = request.body as { ticket_no?: string; content?: string } | null
      if (!body?.ticket_no) return rejected('工单号必填')
      if (!body.content || body.content.trim().length < 2) return rejected('回复内容至少 2 个字')
      return ok({ ticket_no: body.ticket_no, status: 'PROCESSING' })
    }
  },
  {
    method: 'GET',
    path: '/v1/partner/agents',
    handler: () => ok(pageOf(AGENTS, new URLSearchParams('page=1&page_size=20')))
  },
  {
    method: 'POST',
    path: '/v1/partner/agents',
    handler: (request) => {
      const body = request.body as { child_no?: string; level?: number } | null
      if (!body?.child_no) return rejected('下级服务商编号必填')
      // 需求 §5.3：第 4 级提交即拒绝。
      if (body.level !== undefined && body.level > 3) return rejected('代理层级最多三级')
      return ok({ agent_no: 'AG20269999', child_no: body.child_no, level: body.level ?? 2 })
    }
  },
  {
    method: 'POST',
    path: '/v1/partner/agents/status',
    handler: (request) => {
      const body = request.body as { agent_no?: string; status?: string } | null
      if (!body?.agent_no || !body.status) return rejected('代理编号与状态必填')
      return ok({ agent_no: body.agent_no, status: body.status })
    }
  },
  {
    method: 'GET',
    path: '/v1/partner/promoters',
    handler: () => ok(pageOf(PROMOTERS, new URLSearchParams('page=1&page_size=20')))
  },
  {
    method: 'POST',
    path: '/v1/partner/promoters',
    handler: (request) => {
      const body = request.body as { name?: string } | null
      if (!body?.name) return rejected('推广员姓名必填')
      return ok({ promoter_no: 'PM20269999', name: body.name })
    }
  },
  {
    method: 'POST',
    path: '/v1/partner/promoters/status',
    handler: (request) => {
      const body = request.body as { promoter_no?: string; status?: string } | null
      if (!body?.promoter_no || !body.status) return rejected('推广员编号与状态必填')
      return ok({ promoter_no: body.promoter_no, status: body.status })
    }
  },
  {
    method: 'GET',
    path: '/v1/partner/promoters/relations',
    handler: () =>
      ok(
        pageOf(
          [
            {
              relation_no: 'PR20260001',
              promoter_no: 'PM20260001',
              mch_no: 'M202600002',
              bound_at: daysAgo(30),
              status: 'ACTIVE'
            }
          ],
          new URLSearchParams('page=1&page_size=20')
        )
      )
  },
  {
    method: 'GET',
    path: '/v1/partner/announcements',
    handler: () =>
      ok([
        {
          id: 1,
          title: '服务商分润规则版本升级通知',
          content: '2026-12 起分润规则版本 RV-2026-12 生效。',
          published_at: daysAgo(3),
          level: 'IMPORTANT'
        }
      ])
  },

  // -------------------------------------------------- 真实后端契约端点（实测 controller）
  // 停用申请：POST /v1/partner/merchants/status（DeactivationAdminController.java:115）。
  // 只生成申请单；OpenRequest 七字段，deactivate_type=SUSPEND，审批前状态不变。
  {
    method: 'POST',
    path: '/v1/partner/merchants/status',
    handler: (request) => {
      const body = request.body as {
        subject_type?: string
        deactivate_type?: string
        tenant_id?: string
        subject_no?: string
        reason_code?: string
        reason?: string
        approval_no?: string | null
      } | null
      if (!body || !body.subject_type || !body.deactivate_type || !body.tenant_id
        || !body.subject_no || !body.reason_code) {
        return rejected('主体类型、停用类型、租户、主体编号、原因码必填')
      }
      if (body!.subject_type !== 'MCH' || body!.deactivate_type !== 'SUSPEND') {
        return rejected('服务商侧只支持 MCH 主体的 SUSPEND 申请')
      }
      const mch = MERCHANTS.find((row) => row.mch_no === body!.subject_no)
      if (!mch || mch.tenant_id !== body!.tenant_id) return rejected('商户不在你的名下')
      if (!body!.reason || body!.reason.trim().length < 5) return rejected('停用原因至少 5 个字')
      return ok({
        op_no: 'DO202612080001',
        subject_type: 'MCH',
        deactivate_type: 'SUSPEND',
        tenant_id: body!.tenant_id,
        subject_no: body!.subject_no,
        stage: 1,
        status: 'DRAFT',
        reason_code: body!.reason_code,
        submitter: 'sp.a.admin',
        approver: null,
        reviewer: null,
        frozen_at: null,
        inflight_owner_ok: false,
        combine_closed: false,
        settlement_cleared: false,
        approval_no: body!.approval_no ?? null
      })
    }
  },
  // 自助调价：POST /v1/partner/rate/self-adjust（RateAdminController.java:193）。
  // SelfAdjustRequest 六字段；越界直接拒绝不截断；不含成本构成。
  {
    method: 'POST',
    path: '/v1/partner/rate/self-adjust',
    handler: (request) => {
      const body = request.body as {
        mch_tenant_id?: string
        mch_no?: string
        rate_bp?: number
        floor_bp?: number
        cap_bp?: number
        step_bp?: number
      } | null
      if (!body || !body.mch_tenant_id || !body.mch_no || body.rate_bp === undefined) {
        return rejected('商户租户、商户号与新费率必填')
      }
      const mch = MERCHANTS.find((row) => row.mch_no === body!.mch_no)
      if (!mch || mch.tenant_id !== body!.mch_tenant_id) return rejected('商户不在你的名下')
      const floor = body.floor_bp ?? 0
      const cap = body.cap_bp ?? 10_000
      const step = body.step_bp ?? 1
      if (![body.rate_bp, floor, cap, step].every((v) => Number.isInteger(v))) {
        return rejected('费率、下限、上限、步长必须是整数（bp）')
      }
      if (cap <= floor) return rejected('上限必须大于下限')
      if (step <= 0) return rejected('步长必须为正整数')
      // RateIdentityValidator.checkSelfService：越界直接拒绝，不静默截断。
      if (body.rate_bp < floor) return rejected('低于最低可设费率，请联系平台商务')
      if (body.rate_bp > cap) return rejected('高于合同最高费率，请联系平台商务')
      if (body.rate_bp % step !== 0) return rejected('费率必须是步长的整数倍')
      return ok({
        version_no: 'RV-20261208-001',
        tenant_id: body.mch_tenant_id,
        mch_no: body.mch_no,
        rate_bp: body.rate_bp,
        fixed_fee: 0,
        cap_fee: null,
        effective_from: '2026-12-09T00:00:00+08:00',
        status: 'PENDING_EFFECTIVE',
        confirm_doc_ref: null,
        approved_by: null
      })
    }
  },
  // -------------------------------------------------- 后端缺口登记（§18.2 L3515）
  // 以下旧端点后端无等价实现，已从前端删除调用与 fixtures，视图收敛为可归因说明：
  //   GET /v1/partner/merchants/deactivate-preview —— 降级为人工核对清单
  //   GET /v1/partner/qualifications               —— 商户资质台账
  //   GET /v1/partner/source-allocation            —— 号源分配视图
  //   GET /v1/partner/rate                         —— 降级为归因空态 + 表单直填
  //   GET /v1/partner/staff                        —— 子账号列表
  //   GET /v1/partner/roles                        —— 角色列表
  //   GET /v1/partner/channel-auth                 —— 渠道授权状态
  {
    method: 'GET',
    path: '/v1/partner/whitelabel',
    handler: () =>
      ok({
        opened: false,
        note: '白标未开通：入口不显示（需求 §3.10、08 §7 硬规则 7）'
      })
  }
]

export const spFixtureRoutes = [...AUTH_ROUTES, ...ROUTES]

/** sp 端 fixtures 权限码：**不含** channel.cost.*、route.rule.*、open.secret.* 等平台专属码。 */
export const ALL_SP_PERMISSIONS: readonly string[] = [
  'sp.home.read',
  'sp.merchant.read',
  'sp.merchant.detail',
  'sp.merchant.apply',
  'sp.merchant.review',
  'sp.merchant.change',
  'sp.merchant.deactivate',
  'sp.qualification.read',
  'sp.source.read',
  'sp.source.detail',
  'sp.source.alloc',
  'sp.route.view',
  'sp.agent.read',
  'sp.agent.create',
  'sp.agent.status',
  'sp.promoter.read',
  'sp.promoter.create',
  'sp.promoter.status',
  'sp.promoter.relation.read',
  'sp.profit.read',
  'sp.profit.detail',
  'sp.settlement.read',
  'sp.settlement.detail',
  'sp.invoice.read',
  'sp.invoice.detail',
  'sp.invoice.apply',
  'sp.ticket.read',
  'sp.ticket.detail',
  'sp.ticket.create',
  'sp.ticket.reply',
  'sp.profile.self.read',
  'sp.profile.update',
  'sp.profile.submit',
  // 自助试用与转正（§5.1.1）：试用主体在转正前也必须有这两个码，
  // 否则「试用与转正」页(菜单 sp.trial.read)与「申请转正」按钮都不出现，
  // 服务商只能等商务来找它，自助通道等于没开。
  'sp.trial.read',
  'sp.trial.convert',
  'sp.rate.read',
  'sp.rate.write',
  'sp.staff.read',
  'sp.staff.create',
  'sp.staff.status',
  'sp.role.read',
  'sp.channelauth.read'
]

export { createFixtureAdapter }
