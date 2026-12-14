import { createFixtureAdapter, matchEnum, matchKeyword, pageOf } from '@pos-web/request'
import type { FixtureResult, FixtureRoute } from '@pos-web/request'
import { formatFen } from '@pos-web/shared'

/**
 * 直连商户端（dm）fixtures 路由表。
 *
 * 数据域纪律（需求 §7、08 §5）：**不经服务商与号源**，直连持自有商户号与协议版本。
 * 响应里刻意不返回 `sp_no`、`source_no` 的实质值，用于验证"对服务商完全不可见"。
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

const MCH_NO = 'D202600001'
const TENANT = 't300'

const TRADES = Array.from({ length: 18 }, (_v, index) => {
  const amount = 5000 + index * 2400
  const statuses = ['SUCCESS', 'SUCCESS', 'PROCESSING', 'SUCCESS', 'UNKNOWN', 'SUCCESS']
  const status = statuses[index % statuses.length] ?? 'SUCCESS'
  return {
    pay_no: `PD2026120817${String(index + 1).padStart(4, '0')}`,
    out_trade_no: `DOUT${String(index + 1).padStart(6, '0')}`,
    mch_no: MCH_NO,
    app_id: 'app_d202600001',
    scene: index % 2 === 0 ? 'WXPAY_QR' : 'UNION_QR',
    amount,
    amount_display: formatFen(amount),
    fee: Math.round((amount * 25) / 10000),
    paid_amount: status === 'SUCCESS' ? amount : null,
    channel_code: index % 2 === 0 ? 'WXPAY' : 'UNIONPAY',
    // 直连无号源概念；该字段保留为空串，页面不得展示"号源"
    source_no: '',
    status,
    channel_status: status,
    expire_at: minutesAgo(index * 5 - 30),
    paid_at: status === 'SUCCESS' ? minutesAgo(index * 5) : null,
    created_at: minutesAgo(index * 5 + 2)
  }
})

const SETTLEMENTS = [
  {
    settle_no: 'DST20261207001',
    tenant_id: TENANT,
    period: '2026-12-06',
    cycle: 'T1',
    gross: 4286000,
    gross_display: formatFen(4286000),
    fee: 10715,
    refund_amt: 0,
    adjust_amt: 0,
    net: 4275285,
    net_display: formatFen(4275285),
    split_amount: 0,
    penalty_and_arrears: 0,
    status: 'PAID',
    created_at: daysAgo(2),
    calc_at: daysAgo(2),
    confirmed_by: 'dm.admin',
    paid_at: daysAgo(1)
  },
  {
    settle_no: 'DST20261208002',
    tenant_id: TENANT,
    period: '2026-12-07',
    cycle: 'T1',
    gross: 1846200,
    gross_display: formatFen(1846200),
    fee: 4615,
    refund_amt: 12000,
    adjust_amt: 0,
    net: 1829585,
    net_display: formatFen(1829585),
    split_amount: 0,
    penalty_and_arrears: 0,
    status: 'CALCULATED',
    created_at: daysAgo(1),
    calc_at: daysAgo(1),
    confirmed_by: null,
    paid_at: null
  }
]

const APPS = [
  {
    app_id: 'app_d202600001',
    app_name: '连锁总部收款',
    notify_url: 'https://dm.example.com/pay/notify',
    ip_whitelist: '203.0.113.20',
    scene_codes: 'WXPAY_QR,UNION_QR',
    status: 'ENABLED',
    sign_type: 'HMAC_SHA256',
    mch_no: MCH_NO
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
        account_id: 'UDM1',
        tenant_id: 't300',
        tenant_code: body.tenant_code,
        entry: 'DM',
        roles: ['DM_ADMIN'],
        permissions: ALL_DM_PERMISSIONS,
        data_scope: 'DIRECT_MERCHANT',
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
        account_id: 'UDM1',
        tenant_id: 't300',
        tenant_code: 'DEMO',
        entry: 'DM',
        roles: ['DM_ADMIN'],
        permissions: ALL_DM_PERMISSIONS,
        data_scope: 'DIRECT_MERCHANT',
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
        account: { id: 'UDM1', name: '直连管理员' },
        tenant: 't300',
        roles: ['DM_ADMIN'],
        permissions: ALL_DM_PERMISSIONS,
        data_scope: 'DIRECT_MERCHANT',
        entry: 'DM',
        readonly: false,
        pwd_must_change: false
      })
  }
]

const ROUTES: readonly FixtureRoute[] = [
  {
    method: 'GET',
    path: '/v1/dm/home',
    handler: () =>
      ok({
        period: '2026-12-08',
        today_amount_fen: 4286000,
        today_amount_display: formatFen(4286000),
        today_count: 42,
        abnormal_pending: 1,
        pending_settle_fen: 1829585,
        pending_settle_display: formatFen(1829585)
      })
  },
  {
    method: 'GET',
    path: '/v1/dm/trades',
    handler: (request) => {
      const rows = TRADES.filter(
        (row) =>
          matchEnum(request.query.get('status'), row.status) &&
          matchKeyword(request.query.get('keyword'), row.pay_no, row.out_trade_no)
      )
      return ok(pageOf(rows, request.query))
    }
  },
  {
    method: 'GET',
    path: '/v1/dm/trades/detail',
    handler: (request) => {
      const found = TRADES.find((row) => row.pay_no === request.query.get('pay_no'))
      return found ? ok(found) : { code: '40400001', message: '交易不存在', httpStatus: 404 }
    }
  },
  {
    method: 'POST',
    path: '/v1/dm/refunds',
    handler: (request) => {
      const body = request.body as { pay_no?: string; amount?: number } | null
      if (!body?.pay_no) return rejected('原支付单号必填')
      if (!body.amount || body.amount <= 0) return rejected('退款金额必须大于 0')
      const order = TRADES.find((row) => row.pay_no === body.pay_no)
      if (!order) return rejected('原支付单不存在')
      if (!order.paid_amount) return rejected('该笔交易未支付成功，不能退款')
      if (body.amount > order.paid_amount) {
        return rejected(`退款金额超过可退基数 ${formatFen(order.paid_amount)} 元`)
      }
      return ok({
        refund_no: 'DRF202612999',
        out_refund_no: 'DORF999',
        pay_no: body.pay_no,
        amount: body.amount,
        refundable_before: order.paid_amount,
        refundable_after: order.paid_amount - body.amount,
        status: 'PROCESSING'
      })
    }
  },
  {
    method: 'GET',
    path: '/v1/dm/settlements',
    handler: () => ok(SETTLEMENTS)
  },
  {
    method: 'GET',
    path: '/v1/dm/settlements/detail',
    handler: (request) => {
      const found = SETTLEMENTS.find((row) => row.settle_no === request.query.get('settle_no'))
      return found ? ok(found) : { code: '40400001', message: '结算单不存在', httpStatus: 404 }
    }
  },
  {
    method: 'GET',
    path: '/v1/dm/apps',
    handler: () => ok(APPS)
  },
  {
    method: 'POST',
    path: '/v1/dm/apps',
    handler: (request) => {
      const body = request.body as { app_name?: string; notify_url?: string; ip_whitelist?: string } | null
      if (!body?.app_name) return rejected('应用名称必填')
      if (!body.ip_whitelist || !body.ip_whitelist.trim()) {
        return rejected('IP 白名单为空即拒绝，请至少填写一个网段')
      }
      if (body.notify_url && !body.notify_url.startsWith('https://')) {
        return rejected('回调地址必须使用 HTTPS')
      }
      return ok({ app_id: 'app_d202699999', app_name: body.app_name, status: 'ENABLED' })
    }
  },
  {
    method: 'POST',
    path: '/v1/dm/apps/rotate',
    handler: (request) => {
      const body = request.body as { app_id?: string } | null
      if (!body?.app_id) return rejected('应用 ID 必填')
      return ok({ app_id: body.app_id, secret_tail: '7c2e' })
    }
  },
  {
    method: 'GET',
    path: '/v1/dm/profile',
    handler: () =>
      ok({
        mch_no: MCH_NO,
        tenant_id: TENANT,
        mch_name: '某连锁品牌总部',
        // 直连不经服务商：该字段恒为空，页面不得展示"所属服务商"
        sp_no: '',
        entry_mode: 'DIRECT',
        category_code: '5399',
        category_name: '综合零售',
        status: 'ACTIVE',
        risk_level: 'LOW',
        apply_no: 'APD20260301',
        apply_step: 'DONE',
        apply_status: 'APPROVED',
        settle_mode: 'T1',
        combine_pay_enabled: 1,
        sign_status: 'SIGNED',
        sign_protocol_version: 'v2026-07',
        own_merchant_no: 'wx_direct_888',
        credit_code: '91110108MA01CD9E1F'
      })
  },
  {
    method: 'POST',
    path: '/v1/dm/profile',
    handler: (request) => {
      const body = request.body as { mch_name?: string } | null
      if (!body?.mch_name) return rejected('商户名称必填')
      return ok({ mch_no: MCH_NO, mch_name: body.mch_name, status: 'ACTIVE' })
    }
  },
  {
    method: 'POST',
    path: '/v1/dm/profile/submit',
    handler: () => ok({ mch_no: MCH_NO, status: 'PENDING' })
  },

  // -------------------------------------------------- 本轮新增（需求 §7）
  {
    method: 'GET',
    path: '/v1/dm/channel-sign',
    handler: () =>
      ok({
        mch_no: MCH_NO,
        // 直连专属：自有商户号 + 协议版本，不经服务商
        signs: [
          {
            channel_code: 'WXPAY',
            channel_name: '微信支付',
            own_merchant_no: 'wx_direct_888',
            protocol_version: 'v2026-07',
            sign_status: 'SIGNED',
            signed_at: daysAgo(300),
            expire_at: '2027-07-01',
            app_id: 'wx_direct_app_888'
          },
          {
            channel_code: 'UNIONPAY',
            channel_name: '银联·银行',
            own_merchant_no: null,
            protocol_version: '',
            sign_status: 'NOT_SIGNED',
            signed_at: null,
            expire_at: null,
            app_id: null
          }
        ]
      })
  },
  {
    method: 'GET',
    path: '/v1/dm/settle-config',
    handler: () =>
      ok({
        mch_no: MCH_NO,
        settle_mode: 'T1',
        settle_account_name: '某连锁品牌总部',
        settle_account_mask: '6222 **** **** 8899',
        bank_name: '招商银行北京分行',
        verified: true,
        verified_at: daysAgo(300),
        stores: [
          {
            store_no: 'D-ST001',
            store_name: '北京旗舰店',
            settle_mode: 'T1',
            independent: true,
            account_mask: '6222 **** **** 8899'
          },
          {
            store_no: 'D-ST002',
            store_name: '上海旗舰店',
            settle_mode: 'T1',
            independent: true,
            account_mask: '6222 **** **** 9900'
          }
        ]
      })
  },
  {
    method: 'POST',
    path: '/v1/dm/settle-config',
    handler: (request) => {
      const body = request.body as { store_no?: string; settle_mode?: string } | null
      if (!body?.store_no || !body.settle_mode) return rejected('门店与结算方式必填')
      return ok({ store_no: body.store_no, settle_mode: body.settle_mode, verified: false })
    }
  },
  {
    method: 'POST',
    path: '/v1/dm/combine',
    handler: (request) => {
      const body = request.body as { enabled?: boolean } | null
      if (body?.enabled === undefined) return rejected('请指定合单开关目标状态')
      // 需求 §7：合单四前置——协议 / 渠道 / 风控 / 独立结算，任一未过即拒绝。
      if (body.enabled) {
        return ok({
          enabled: true,
          preconditions: [
            { key: 'PROTOCOL', label: '渠道协议已签', passed: true },
            { key: 'CHANNEL', label: '渠道支持合单', passed: true },
            { key: 'RISK', label: '风控无限制新增', passed: true },
            { key: 'SETTLE', label: '独立结算已配置', passed: true }
          ]
        })
      }
      return ok({ enabled: false, preconditions: [] })
    }
  },
  {
    method: 'GET',
    path: '/v1/dm/recon',
    handler: () =>
      ok([
        {
          batch_no: 'DRC20261207001',
          period: '2026-12-07',
          diff_count: 1,
          status: 'DIFF_PENDING',
          matched_amount_fen: 4286000,
          matched_amount_display: formatFen(4286000)
        },
        {
          batch_no: 'DRC20261206001',
          period: '2026-12-06',
          diff_count: 0,
          status: 'MATCHED',
          matched_amount_fen: 3980000,
          matched_amount_display: formatFen(3980000)
        }
      ])
  },
  {
    method: 'GET',
    path: '/v1/dm/recon/detail',
    handler: (request) =>
      ok({
        batch_no: request.query.get('batch_no'),
        period: '2026-12-07',
        status: 'DIFF_PENDING',
        diffs: [
          {
            diff_type: 'AMOUNT_MISMATCH',
            pay_no: 'PD20261208170001',
            platform_fen: 5000,
            channel_fen: 4900,
            diff_fen: 100,
            status: 'PENDING'
          }
        ]
      })
  }
]

export const dmFixtureRoutes = [...AUTH_ROUTES, ...ROUTES]

/** dm 端 fixtures 权限码（直连只有自己的域，无号源/服务商概念）。 */
export const ALL_DM_PERMISSIONS: readonly string[] = [
  'dm.home.read',
  'dm.trade.read',
  'dm.trade.detail',
  'dm.refund.apply',
  'dm.settlement.read',
  'dm.settlement.detail',
  'dm.app.read',
  'dm.app.create',
  'dm.app.rotate',
  'dm.profile.read',
  'dm.profile.update',
  'dm.profile.submit'
]

export { createFixtureAdapter }
