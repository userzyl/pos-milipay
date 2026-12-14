import { createFixtureAdapter, matchEnum, matchKeyword, pageOf } from '@pos-web/request'
import type { FixtureResult, FixtureRoute } from '@pos-web/request'
import { formatFen } from '@pos-web/shared'

/**
 * 商户端（mch）fixtures 路由表（见 docs/前端交付分解与共同基准 §4）。
 *
 * 数据域纪律（需求 §7 硬规则 1）：**不出现服务商、号源、渠道成本字段**。
 * 这里刻意不返回 `sp_no` 之外的服务商信息，也不返回 `cost_bp`，用于验证字段白名单。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

const NOW = new Date('2026-12-08T17:30:00+08:00')
const minutesAgo = (m: number): string => new Date(NOW.getTime() - m * 60_000).toISOString()
const daysAgo = (d: number): string => new Date(NOW.getTime() - d * 86_400_000).toISOString()

const MCH_NO = 'M202600001'
const MCH_NAME = '张三火锅店'
const TENANT = 't200'

const STORES = [
  {
    id: 1,
    store_no: 'ST001',
    store_name: '望京店',
    address: '北京市朝阳区望京街 9 号',
    business_hours: '10:00–22:00',
    app_id: 'app_m202600001',
    status: 'ACTIVE'
  },
  {
    id: 2,
    store_no: 'ST002',
    store_name: '国贸店',
    address: '北京市朝阳区建国门外大街 1 号',
    business_hours: '10:00–22:00',
    app_id: 'app_m202600001',
    status: 'ACTIVE'
  },
  {
    id: 3,
    store_no: 'ST003',
    store_name: '中关村店（筹备）',
    address: '北京市海淀区中关村大街 1 号',
    business_hours: '待定',
    app_id: 'app_m202600001',
    status: 'DISABLED'
  }
]

const TERMINALS = [
  {
    id: 1,
    terminal_no: 'T-001',
    store_no: 'ST001',
    device_type: 'CLOUD_SPEAKER',
    bind_status: 'BOUND',
    status: 'ONLINE',
    bound_at: daysAgo(120),
    last_online_at: minutesAgo(2)
  },
  {
    id: 2,
    terminal_no: 'T-002',
    store_no: 'ST001',
    device_type: 'SCANNER',
    bind_status: 'BOUND',
    status: 'ONLINE',
    bound_at: daysAgo(120),
    last_online_at: minutesAgo(4)
  },
  {
    id: 3,
    terminal_no: 'T-003',
    store_no: 'ST002',
    device_type: 'POS',
    bind_status: 'BOUND',
    status: 'OFFLINE',
    bound_at: daysAgo(60),
    last_online_at: minutesAgo(320)
  },
  {
    id: 4,
    terminal_no: 'T-004',
    store_no: 'ST002',
    device_type: 'CLOUD_SPEAKER',
    bind_status: 'UNBOUND',
    status: 'OFFLINE',
    bound_at: null,
    last_online_at: null
  }
]

const TRADES = Array.from({ length: 26 }, (_v, index) => {
  const amount = 1200 + index * 370
  const statuses = ['SUCCESS', 'SUCCESS', 'SUCCESS', 'PROCESSING', 'UNKNOWN', 'REFUNDED']
  const status = statuses[index % statuses.length] ?? 'SUCCESS'
  const store = STORES[index % 2]
  return {
    pay_no: `P2026120817${String(index + 1).padStart(4, '0')}`,
    out_trade_no: `OUT${String(index + 1).padStart(6, '0')}`,
    store_no: store?.store_no ?? 'ST001',
    store_name: store?.store_name ?? '望京店',
    terminal_no: index % 3 === 0 ? 'T-001' : index % 3 === 1 ? 'T-002' : null,
    scene: index % 2 === 0 ? 'WXPAY_QR' : 'ALIPAY_QR',
    amount,
    amount_display: formatFen(amount),
    paid_amount: status === 'SUCCESS' || status === 'REFUNDED' ? amount : null,
    refunded_amount: status === 'REFUNDED' ? amount : 0,
    status,
    created_at: minutesAgo(index * 7 + 3)
  }
})

const REFUNDS = [
  {
    refund_no: 'RF20261208001',
    pay_no: 'P20261208170001',
    out_refund_no: 'ORF000001',
    amount: 12800,
    amount_display: formatFen(12800),
    reason: '顾客取消订单',
    status: 'SUCCESS',
    apply_by: '店长-王',
    approve_by: '管理员-张',
    created_at: minutesAgo(40)
  },
  {
    refund_no: 'RF20261208002',
    pay_no: 'P20261208170002',
    out_refund_no: 'ORF000002',
    amount: 5000,
    amount_display: formatFen(5000),
    reason: '商品缺货部分退款',
    status: 'PENDING',
    apply_by: '收银员-李',
    approve_by: null,
    created_at: minutesAgo(12)
  },
  {
    refund_no: 'RF20261208003',
    pay_no: 'P20261208170003',
    out_refund_no: 'ORF000003',
    amount: 2300,
    amount_display: formatFen(2300),
    reason: '重复支付',
    status: 'FAILED',
    apply_by: '收银员-李',
    approve_by: '管理员-张',
    created_at: minutesAgo(90)
  }
]

const SETTLEMENTS = [
  {
    settle_no: 'ST20261207001',
    period: '2026-12-06',
    gross: 1864200,
    gross_display: formatFen(1864200),
    fee: 7084,
    refund_amt: 12800,
    net: 1854316,
    net_display: formatFen(1854316),
    status: 'PAID',
    arrive_at: daysAgo(1)
  },
  {
    settle_no: 'ST20261208002',
    period: '2026-12-07',
    gross: 984300,
    gross_display: formatFen(984300),
    fee: 3740,
    refund_amt: 0,
    net: 980560,
    net_display: formatFen(980560),
    status: 'CONFIRMED',
    arrive_at: null
  }
]

const INVOICES = [
  {
    invoice_no: 'IV202611001',
    invoice_type: 'NORMAL',
    origin_invoice_no: null,
    scope: 'SETTLE_FEE',
    period: '2026-11',
    request_no: 'REQ202611001',
    amount: 128000,
    tax_rate_bp: 600,
    tax_amount: 7680,
    buyer_name: '张三火锅店',
    status: 'ISSUED',
    requested_at: daysAgo(20),
    issued_at: daysAgo(18),
    delivered_at: daysAgo(18),
    file_ref: 'inv/IV202611001.pdf'
  }
]

const TICKETS = [
  {
    ticket_no: 'TK20261208001',
    type: 'TECH',
    title: '云喇叭无声',
    status: 'PROCESSING',
    updated_at: minutesAgo(30),
    first_reply_deadline: minutesAgo(-30),
    content: '望京店云喇叭不播报，已重启仍无效。'
  },
  {
    ticket_no: 'TK20261206002',
    type: 'BILLING',
    title: '结算金额疑问',
    status: 'CLOSED',
    updated_at: daysAgo(1),
    first_reply_deadline: daysAgo(2),
    content: '12-04 结算净额与预期差 12 元。'
  }
]

const STAFF = [
  {
    user_no: 'MU001',
    login_name: 'mch.admin',
    display_name: '张三',
    role_code: 'MCH_ADMIN',
    role_name: '商户管理员',
    status: 'ACTIVE',
    store_scope: '全部门店',
    last_login_at: minutesAgo(15)
  },
  {
    user_no: 'MU002',
    login_name: 'mch.manager',
    display_name: '王店长',
    role_code: 'MCH_MANAGER',
    role_name: '店长',
    status: 'ACTIVE',
    store_scope: '望京店',
    last_login_at: minutesAgo(120)
  },
  {
    user_no: 'MU003',
    login_name: 'mch.cashier',
    display_name: '李收银',
    role_code: 'MCH_CASHIER',
    role_name: '收银员',
    status: 'DISABLED',
    store_scope: '望京店',
    last_login_at: daysAgo(5)
  }
]

const APPS = [
  {
    app_id: 'app_m202600001',
    app_name: '收银小程序',
    status: 'ENABLED',
    secret_tail: '8f2c',
    sign_type: 'HMAC_SHA256',
    callback_url: 'https://mch.example.com/pay/notify',
    ip_whitelist: '203.0.113.10',
    rotate_due_at: minutesAgo(-3 * 1440),
    created_at: daysAgo(400)
  },
  {
    app_id: 'app_m202600002',
    app_name: '自助点餐机',
    status: 'DISABLED',
    secret_tail: '1a9d',
    sign_type: 'HMAC_SHA256',
    callback_url: '',
    ip_whitelist: '',
    rotate_due_at: null,
    created_at: daysAgo(30)
  }
]

/** 收款码（需求 §4：门店码 / 终端码 / 固定码）。 */
const QR_CODES = STORES.filter((store) => store.status === 'ACTIVE').flatMap((store) => [
  {
    qr_no: `QR-FIX-${store.store_no}`,
    qr_type: 'STORE_FIXED',
    store_no: store.store_no,
    store_name: store.store_name,
    terminal_no: null,
    amount_mode: 'FIXED_OPEN',
    status: 'ACTIVE',
    scan_count_30d: 1842,
    created_at: daysAgo(120)
  },
  {
    qr_no: `QR-TERM-${store.store_no}-T001`,
    qr_type: 'TERMINAL',
    store_no: store.store_no,
    store_name: store.store_name,
    terminal_no: 'T-001',
    amount_mode: 'INPUT_AMOUNT',
    status: 'ACTIVE',
    scan_count_30d: 640,
    created_at: daysAgo(120)
  }
])

/** 资质台账（需求 §6.12）。 */
const QUALIFICATIONS = [
  {
    qual_no: 'QU2026001',
    qual_type: 'BUSINESS_LICENSE',
    qual_name: '营业执照',
    cert_no: '91110105MA01AB2C3D',
    issuer: '北京市朝阳区市场监督管理局',
    valid_from: '2020-03-12',
    valid_to: '2040-03-11',
    annual_check: 'PASSED',
    status: 'VALID',
    version: 2,
    file_ref: 'qual/bl-2026.pdf',
    category_required: true
  },
  {
    qual_no: 'QU2026002',
    qual_type: 'FOOD_LICENSE',
    qual_name: '食品经营许可证',
    cert_no: 'JY11101050012345',
    issuer: '北京市朝阳区市场监督管理局',
    valid_from: '2023-06-01',
    valid_to: '2026-12-25',
    annual_check: 'PENDING',
    status: 'EXPIRING',
    version: 1,
    file_ref: 'qual/food-2023.pdf',
    category_required: true
  },
  {
    qual_no: 'QU2026003',
    qual_type: 'LEGAL_ID',
    qual_name: '法人身份证',
    cert_no: '1101**********1234',
    issuer: '北京市公安局',
    valid_from: '2016-01-01',
    valid_to: '2036-01-01',
    annual_check: 'NOT_REQUIRED',
    status: 'VALID',
    version: 1,
    file_ref: 'qual/id-2026.pdf',
    category_required: true
  }
]

/** 风险处置（需求 §12.3 四项联动）。 */
const RISK_DISPOSITIONS = [
  {
    disposition_no: 'RD20261208001',
    disposition_type: 'LIMIT_HALF',
    risk_level: 'MEDIUM',
    reason: '夜间退款占比异常（38%），触发规则 RR-003',
    effective_from: daysAgo(2),
    effective_to: daysAgo(-5),
    operator: '平台风控',
    status: 'ACTIVE',
    impact: '单笔限额由 ¥5,000 调整为 ¥2,500'
  },
  {
    disposition_no: 'RD20261120002',
    disposition_type: 'RESTRICT_NEW',
    risk_level: 'HIGH',
    reason: '疑似套现，待补充交易凭证',
    effective_from: daysAgo(20),
    effective_to: daysAgo(5),
    operator: '平台风控',
    status: 'RELEASED',
    impact: '限制新增交易，已解除'
  }
]

const AUTH_ROUTES: readonly FixtureRoute[] = [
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
        account_id: 'MU001',
        tenant_id: 't200',
        tenant_code: body.tenant_code,
        entry: 'MCH',
        roles: ['MCH_ADMIN'],
        permissions: ALL_MCH_PERMISSIONS,
        data_scope: 'MERCHANT',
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
        account_id: 'MU001',
        tenant_id: 't200',
        tenant_code: 'DEMO',
        entry: 'MCH',
        roles: ['MCH_ADMIN'],
        permissions: ALL_MCH_PERMISSIONS,
        data_scope: 'MERCHANT',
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
        account: { id: 'MU001', name: '张三' },
        tenant: 't200',
        roles: ['MCH_ADMIN'],
        permissions: ALL_MCH_PERMISSIONS,
        data_scope: 'MERCHANT',
        entry: 'MCH',
        readonly: false,
        pwd_must_change: false
      })
  }
]

const ROUTES: readonly FixtureRoute[] = [
  {
    method: 'GET',
    path: '/v1/mch/home',
    handler: () =>
      ok({
        period: '2026-12-08',
        today_amount_fen: 1284600,
        today_amount_display: formatFen(1284600),
        today_count: 96,
        abnormal_pending: 3,
        pending_settle_fen: 980560,
        pending_settle_display: formatFen(980560),
        arrive_estimate: '2026-12-09 11:00 前',
        alerts: [
          { code: 'UNKNOWN_PENDING', label: '有 2 笔交易待渠道确认', tone: 'warn' },
          { code: 'TERMINAL_OFFLINE', label: 'T-003 终端离线超 5 小时', tone: 'warn' },
          { code: 'QUAL_EXPIRING', label: '食品经营许可证 17 天后到期', tone: 'warn' }
        ]
      })
  },
  {
    method: 'GET',
    path: '/v1/mch/trades',
    handler: (request) => {
      const rows = TRADES.filter(
        (row) =>
          matchEnum(request.query.get('status'), row.status) &&
          matchEnum(request.query.get('store_no'), row.store_no) &&
          matchKeyword(request.query.get('keyword'), row.pay_no, row.out_trade_no)
      )
      return ok(pageOf(rows, request.query))
    }
  },
  {
    method: 'GET',
    path: '/v1/mch/trades/detail',
    handler: (request) => {
      const found = TRADES.find((row) => row.pay_no === request.query.get('pay_no'))
      if (!found) return { code: '40400001', message: '交易不存在', httpStatus: 404 }
      return ok({
        ...found,
        // 需求 §9.9：轨迹五字段；"不转移也有记录"。
        timeline: [
          { time: found.created_at, title: '下单成功', detail: `支付单 ${found.pay_no}` },
          { time: found.created_at, title: '渠道已受理', detail: '微信支付受理' },
          {
            time: found.paid_amount ? found.created_at : '',
            title: found.status === 'SUCCESS' ? '支付成功' : '等待渠道终态',
            detail: found.status === 'SUCCESS' ? '已收到支付成功通知' : '未收到终态，按查单梯度收敛'
          }
        ],
        refundable_fen: found.paid_amount ? found.paid_amount - found.refunded_amount : 0,
        refundable_display: formatFen(
          found.paid_amount ? found.paid_amount - found.refunded_amount : 0
        )
      })
    }
  },
  {
    method: 'GET',
    path: '/v1/mch/refunds',
    handler: (request) =>
      ok(REFUNDS.filter((row) => matchEnum(request.query.get('status'), row.status)))
  },
  {
    method: 'GET',
    path: '/v1/mch/refunds/detail',
    handler: (request) => {
      const found = REFUNDS.find((row) => row.refund_no === request.query.get('refund_no'))
      return found ? ok(found) : { code: '40400001', message: '退款单不存在', httpStatus: 404 }
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/refunds',
    handler: (request) => {
      const body = request.body as { pay_no?: string; amount?: number; reason?: string } | null
      if (!body?.pay_no) return rejected('原支付单号必填')
      if (!body.amount || body.amount <= 0) return rejected('退款金额必须大于 0')
      const order = TRADES.find((row) => row.pay_no === body.pay_no)
      if (!order) return rejected('原支付单不存在')
      if (!order.paid_amount) return rejected('该笔交易未支付成功，不能退款')
      const refundable = order.paid_amount - order.refunded_amount
      // 需求 §9.4：超过可退基数直接拒绝，不做截断。
      if (body.amount > refundable) {
        return rejected(`退款金额超过可退基数 ${formatFen(refundable)} 元`)
      }
      if (!body.reason || body.reason.trim().length < 2) return rejected('退款原因至少 2 个字')
      return ok({
        refund_no: 'RF20261208999',
        status: 'PENDING',
        amount: body.amount,
        amount_display: formatFen(body.amount)
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/refunds/approve',
    handler: (request) => {
      const body = request.body as { refund_no?: string } | null
      if (!body?.refund_no) return rejected('退款单号必填')
      const found = REFUNDS.find((row) => row.refund_no === body.refund_no)
      if (!found) return rejected('退款单不存在')
      // 需求 §18.2 硬规则 5：退款按角色开关，收银员默认只能查。
      return ok({ ...found, status: 'APPROVED' })
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/refunds/execute',
    handler: (request) => {
      const body = request.body as { refund_no?: string } | null
      if (!body?.refund_no) return rejected('退款单号必填')
      return ok({ refund_no: body.refund_no, status: 'PROCESSING' })
    }
  },
  {
    method: 'GET',
    path: '/v1/mch/settlements',
    handler: () => ok(SETTLEMENTS)
  },
  {
    method: 'GET',
    path: '/v1/mch/settlements/detail',
    handler: (request) => {
      const found = SETTLEMENTS.find((row) => row.settle_no === request.query.get('settle_no'))
      return found ? ok(found) : { code: '40400001', message: '结算单不存在', httpStatus: 404 }
    }
  },
  {
    method: 'GET',
    path: '/v1/mch/recon/batches',
    handler: () =>
      ok([
        {
          batch_no: 'RC20261207001',
          period: '2026-12-07',
          diff_count: 2,
          status: 'DIFF_PENDING'
        },
        { batch_no: 'RC20261206001', period: '2026-12-06', diff_count: 0, status: 'MATCHED' }
      ])
  },
  {
    method: 'GET',
    path: '/v1/mch/recon/batches/detail',
    handler: (request) =>
      ok({
        batch_no: request.query.get('batch_no'),
        period: '2026-12-07',
        diff_count: 2,
        status: 'DIFF_PENDING',
        diffs: [
          {
            diff_type: 'AMOUNT_MISMATCH',
            pay_no: 'P20261208170001',
            platform_fen: 12800,
            channel_fen: 12600,
            diff_fen: 200
          },
          {
            diff_type: 'CHANNEL_ONLY',
            pay_no: null,
            platform_fen: 0,
            channel_fen: 45800,
            diff_fen: 45800
          }
        ]
      })
  },
  {
    method: 'GET',
    path: '/v1/mch/recon/batches/download',
    handler: () => ok('fixture-recon-csv')
  },
  {
    method: 'GET',
    path: '/v1/mch/invoices',
    handler: () => ok(INVOICES)
  },
  {
    method: 'GET',
    path: '/v1/mch/invoices/detail',
    handler: (request) => {
      const found = INVOICES.find((row) => row.invoice_no === request.query.get('invoice_no'))
      return found ? ok(found) : { code: '40400001', message: '发票不存在', httpStatus: 404 }
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/invoices',
    handler: (request) => {
      const body = request.body as { period?: string; amount?: number } | null
      if (!body?.period) return rejected('账期必填')
      if (!body.amount || body.amount <= 0) return rejected('开票金额必须大于 0')
      return ok({ invoice_no: 'IV202612999', status: 'REQUESTED' })
    }
  },
  {
    method: 'GET',
    path: '/v1/mch/stores',
    handler: () => ok(STORES)
  },
  {
    method: 'POST',
    path: '/v1/mch/stores',
    handler: (request) => {
      const body = request.body as { store_name?: string; address?: string } | null
      if (!body?.store_name) return rejected('门店名称必填')
      if (!body.address) return rejected('门店地址必填')
      return ok({ ...STORES[0], store_no: 'ST009', store_name: body.store_name })
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/stores/status',
    handler: (request) => {
      const body = request.body as { store_no?: string; status?: string } | null
      if (!body?.store_no || !body.status) return rejected('门店号与状态必填')
      const found = STORES.find((row) => row.store_no === body.store_no)
      // 需求 §6.8：门店下还有在线终端时停用需先解绑。
      const online = TERMINALS.filter(
        (row) => row.store_no === body.store_no && row.bind_status === 'BOUND'
      )
      if (body.status === 'DISABLED' && online.length > 0) {
        return rejected(`该门店仍有 ${online.length} 台已绑定终端，请先解绑`)
      }
      return ok({ ...(found ?? STORES[0]), status: body.status })
    }
  },
  {
    method: 'GET',
    path: '/v1/mch/terminals',
    handler: () => ok(TERMINALS)
  },
  {
    method: 'POST',
    path: '/v1/mch/terminals',
    handler: (request) => {
      const body = request.body as { terminal_no?: string; store_no?: string } | null
      if (!body?.terminal_no || !body.store_no) return rejected('终端号与门店必填')
      if (TERMINALS.some((row) => row.terminal_no === body.terminal_no)) {
        return rejected(`终端号 ${body.terminal_no} 已存在`)
      }
      return ok({ ...TERMINALS[3], terminal_no: body.terminal_no, store_no: body.store_no })
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/terminals/unbind',
    handler: (request) => {
      const body = request.body as { id?: number } | null
      if (body?.id === undefined) return rejected('终端 ID 必填')
      return ok({ id: body.id, bind_status: 'UNBOUND' })
    }
  },
  {
    method: 'GET',
    path: '/v1/mch/apps',
    handler: () => ok(APPS)
  },
  {
    method: 'POST',
    path: '/v1/mch/apps',
    handler: (request) => {
      const body = request.body as
        | { app_name?: string; callback_url?: string; ip_whitelist?: string }
        | null
      if (!body?.app_name) return rejected('应用名称必填')
      // 需求 08 §4.1 硬规则 2/3：IP 白名单为空即拒绝，回调必须 HTTPS。
      if (!body.ip_whitelist || !body.ip_whitelist.trim()) {
        return rejected('IP 白名单为空即拒绝，请至少填写一个网段')
      }
      if (body.callback_url && !body.callback_url.startsWith('https://')) {
        return rejected('回调地址必须使用 HTTPS')
      }
      return ok({
        app_id: 'app_m202699999',
        app_name: body.app_name,
        status: 'ENABLED',
        secret_tail: '0000',
        app_secret: 'sk_fixture_once_only_0000',
        notice: '该密钥只显示一次，关闭后不可再查'
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/apps/rotate',
    handler: (request) => {
      const body = request.body as { app_id?: string } | null
      if (!body?.app_id) return rejected('应用 ID 必填')
      return ok({
        app_id: body.app_id,
        app_secret: 'sk_fixture_once_only_rotated_9f8e',
        secret_tail: '9f8e',
        notice: '旧密钥 24 小时后失效，轮换期双密钥并存'
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/apps/status',
    handler: (request) => {
      const body = request.body as { app_id?: string; status?: string } | null
      if (!body?.app_id || !body.status) return rejected('应用 ID 与状态必填')
      return ok({ app_id: body.app_id, status: body.status })
    }
  },
  {
    method: 'GET',
    path: '/v1/mch/staff',
    handler: (request) => {
      const rows = STAFF.filter(
        (row) =>
          matchEnum(request.query.get('status'), row.status) &&
          matchKeyword(request.query.get('keyword'), row.login_name, row.display_name)
      )
      return ok(pageOf(rows, request.query))
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/staff',
    handler: (request) => {
      const body = request.body as
        | { login_name?: string; display_name?: string; role_code?: string }
        | null
      if (!body?.login_name || !body.display_name) return rejected('登录名与姓名必填')
      if (!body.role_code) return rejected('角色必选')
      if (STAFF.some((row) => row.login_name === body.login_name)) {
        return rejected(`登录名 ${body.login_name} 已存在`)
      }
      return ok({ ...STAFF[0], user_no: 'MU999', login_name: body.login_name })
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/staff/role',
    handler: (request) => {
      const body = request.body as { user_no?: string; role_code?: string } | null
      if (!body?.user_no || !body.role_code) return rejected('账号与角色必填')
      return ok({ user_no: body.user_no, role_code: body.role_code })
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/staff/status',
    handler: (request) => {
      const body = request.body as { user_no?: string; status?: string } | null
      if (!body?.user_no || !body.status) return rejected('账号与状态必填')
      // 需求 §3.11：不能停用自己。
      if (body.user_no === 'MU001' && body.status === 'DISABLED') {
        return rejected('不能停用当前登录账号')
      }
      return ok({ user_no: body.user_no, status: body.status })
    }
  },
  {
    method: 'GET',
    path: '/v1/mch/tickets',
    handler: (request) => ok(TICKETS.filter((row) => matchEnum(request.query.get('status'), row.status)))
  },
  {
    method: 'GET',
    path: '/v1/mch/tickets/detail',
    handler: (request) => {
      const found = TICKETS.find((row) => row.ticket_no === request.query.get('ticket_no'))
      return found ? ok(found) : { code: '40400001', message: '工单不存在', httpStatus: 404 }
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/tickets',
    handler: (request) => {
      const body = request.body as { title?: string; content?: string; type?: string } | null
      if (!body?.title) return rejected('工单标题必填')
      if (!body.content || body.content.trim().length < 5) return rejected('问题描述至少 5 个字')
      return ok({ ticket_no: 'TK20261208999', status: 'PENDING' })
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/tickets/reply',
    handler: (request) => {
      const body = request.body as { ticket_no?: string; content?: string } | null
      if (!body?.ticket_no) return rejected('工单号必填')
      if (!body.content || body.content.trim().length < 2) return rejected('回复内容至少 2 个字')
      return ok({ ticket_no: body.ticket_no, status: 'PROCESSING' })
    }
  },
  {
    method: 'GET',
    path: '/v1/mch/announcements',
    handler: () =>
      ok([
        {
          id: 1,
          title: '2026-12 结算周期调整通知',
          content: '12 月 31 日结算提前至 12 月 30 日 18:00 前完成。',
          published_at: daysAgo(2),
          level: 'IMPORTANT'
        }
      ])
  },
  {
    method: 'GET',
    path: '/v1/mch/profile',
    handler: () =>
      ok({
        mch_no: MCH_NO,
        tenant_id: TENANT,
        mch_name: MCH_NAME,
        entry_mode: 'INDIRECT',
        category_code: '5812',
        category_name: '餐饮服务',
        status: 'ACTIVE',
        risk_level: 'LOW',
        rate_bp: 38,
        rate_display: '0.38%',
        apply_no: 'AP20261120001',
        apply_step: 'DONE',
        apply_status: 'APPROVED',
        settle_mode: 'T1',
        contact_mobile_mask: '138****8801'
      })
  },
  {
    method: 'POST',
    path: '/v1/mch/profile',
    handler: (request) => {
      const body = request.body as { mch_name?: string } | null
      if (!body?.mch_name) return rejected('商户名称必填')
      return ok({ mch_no: MCH_NO, mch_name: body.mch_name, status: 'ACTIVE' })
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/apply',
    handler: (request) => {
      const body = request.body as { change_type?: string } | null
      if (!body?.change_type) return rejected('变更类型必选')
      return ok({ apply_no: 'AP202612999', status: 'PENDING' })
    }
  },
  {
    method: 'POST',
    path: '/v1/mch/entity/{type}',
    handler: (request) => {
      const type = request.pathParams['type']
      const body = request.body as { name?: string } | null
      if (!body?.name) return rejected('名称必填')
      return ok({ entity_type: type, name: body.name, status: 'SUBMITTED' })
    }
  },
  {
    method: 'GET',
    path: '/v1/mch/export',
    handler: () => ok({ export_no: 'EX20261208MCH', status: 'RUNNING', row_cnt: null })
  },
  {
    method: 'GET',
    path: '/v1/helper/ping',
    handler: () => ok({ ok: true, server_time: NOW.toISOString() })
  },

  // -------------------------------------------------- 本轮新增（需求 §4 / §6.12 / §12.3）
  {
    method: 'GET',
    path: '/v1/mch/qrcodes',
    handler: (request) =>
      ok(QR_CODES.filter((row) => matchEnum(request.query.get('store_no'), row.store_no)))
  },
  {
    method: 'GET',
    path: '/v1/mch/qualifications',
    handler: (request) =>
      ok(QUALIFICATIONS.filter((row) => matchEnum(request.query.get('status'), row.status)))
  },
  {
    method: 'GET',
    path: '/v1/mch/risk/dispositions',
    handler: () => ok(RISK_DISPOSITIONS)
  },
  {
    method: 'POST',
    path: '/v1/mch/selfcheck',
    handler: () => ok({ passed: true, items: [], checked_at: NOW.toISOString() })
  }
]

export const mchFixtureRoutes = [...AUTH_ROUTES, ...ROUTES]

/** mch 端 fixtures 权限码：商户只有自己的域，**不含**渠道/成本/路由。 */
export const ALL_MCH_PERMISSIONS: readonly string[] = [
  'mch.home.read',
  'mch.trade.read',
  'mch.trade.detail',
  'mch.refund.read',
  'mch.refund.detail',
  'mch.refund.apply',
  'mch.refund.approve',
  'mch.refund.execute',
  'mch.settlement.read',
  'mch.settlement.detail',
  'mch.recon.read',
  'mch.recon.detail',
  'mch.recon.download',
  'mch.invoice.read',
  'mch.invoice.detail',
  'mch.invoice.apply',
  'mch.store.read',
  'mch.store.write',
  'mch.store.status',
  'mch.terminal.read',
  'mch.terminal.write',
  'mch.terminal.unbind',
  'mch.app.read',
  'mch.app.write',
  'mch.app.rotate',
  'mch.app.status',
  'mch.staff.read',
  'mch.staff.create',
  'mch.staff.role',
  'mch.staff.status',
  'mch.ticket.read',
  'mch.ticket.detail',
  'mch.ticket.create',
  'mch.ticket.reply',
  'mch.profile.read',
  'mch.profile.update',
  'mch.apply.write',
  'mch.entity.write',
  'mch.qr.read',
  'mch.qualification.read',
  'mch.risk.read'
]

export { createFixtureAdapter }
