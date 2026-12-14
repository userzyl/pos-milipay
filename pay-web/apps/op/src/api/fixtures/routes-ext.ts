import type { FixtureResult, FixtureRoute } from '@pos-web/request'
import { matchEnum, matchKeyword, pageOf } from '@pos-web/request'
import { formatFen } from '@pos-web/shared'
import { MERCHANTS, SERVICE_PROVIDERS, SOURCES, TENANTS, daysAgo, minutesAgo } from './seed'

/**
 * 运营端补齐能力的 fixtures（需求 §4.10 / §4.12 / §4.13 / §5.5 / §6.12 / §3.12.3）。
 *
 * 单独成文件而不塞进 `routes.ts`：那份已经 1100+ 行，再堆会让它难以维护。
 * 纪律与 `routes.ts` 一致——**只做筛选、分页、状态赋值，不做金额推导**，
 * 展示串一律用 `formatFen` 在种子层生成。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const notFound = (message: string): FixtureResult => ({
  code: '40400001',
  message,
  httpStatus: 404
})
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

// ------------------------------------------------------------------ 停用作业链（§5.5、§6.13.2）

/** 六步链：需求 §5.5 的固定顺序，不可跳步。 */
const DEACTIVATE_STEPS = [
  'APPLY',
  'IMPACT_PREVIEW',
  'IN_TRANSIT_CONFIRM',
  'HANDOVER',
  'PLATFORM_APPROVE',
  'EXECUTED'
] as const

interface DeactivateOrder {
  readonly order_no: string
  readonly subject_type: string
  readonly subject_no: string
  readonly subject_name: string
  readonly tenant_id: string
  readonly applicant: string
  readonly current_step: number
  readonly step_code: string
  readonly reason: string
  readonly status: string
  readonly in_transit_count: number
  readonly in_transit_amount_fen: number
  readonly in_transit_amount_display: string
  readonly created_at: string
  readonly approved_by: string | null
}

const DEACTIVATE_ORDERS: readonly DeactivateOrder[] = [
  {
    order_no: 'DA20261208001',
    subject_type: 'SP',
    subject_no: 'SP20260003',
    subject_name: 'C 公司（美业连锁）',
    tenant_id: TENANTS.spC,
    applicant: 'sp.c.admin',
    current_step: 4,
    step_code: 'PLATFORM_APPROVE',
    reason: '渠道协议到期未续签，业务终止',
    status: 'PENDING',
    in_transit_count: 0,
    in_transit_amount_fen: 0,
    in_transit_amount_display: formatFen(0),
    created_at: daysAgo(3),
    approved_by: null
  },
  {
    order_no: 'DA20261205002',
    subject_type: 'MCH',
    subject_no: 'M202600004',
    subject_name: '某物业公司',
    tenant_id: TENANTS.mchEstate,
    applicant: 'sp.a.admin',
    current_step: 6,
    step_code: 'EXECUTED',
    reason: '商户营业执照已注销',
    status: 'EXECUTED',
    in_transit_count: 0,
    in_transit_amount_fen: 0,
    in_transit_amount_display: formatFen(0),
    created_at: daysAgo(6),
    approved_by: 'admin'
  },
  {
    order_no: 'DA20261208003',
    subject_type: 'MCH',
    subject_no: 'M202600002',
    subject_name: '李四奶茶店',
    tenant_id: TENANTS.mchMilkTea,
    applicant: 'sp.a.admin',
    current_step: 3,
    step_code: 'IN_TRANSIT_CONFIRM',
    reason: '商户主动申请停用，待处理在途',
    status: 'PENDING',
    in_transit_count: 3,
    in_transit_amount_fen: 16400,
    in_transit_amount_display: formatFen(16400),
    created_at: minutesAgo(300),
    approved_by: null
  }
]

// ------------------------------------------------------------------ 授权令牌与证书台账（§4.12）

interface CredentialRow {
  readonly credential_no: string
  readonly credential_type: string
  readonly channel_code: string
  readonly channel_name: string
  readonly source_no: string
  readonly serial_mask: string
  readonly expire_date: string
  readonly status: string
  readonly version: number
  readonly active: boolean
  readonly reauth_needed: boolean
}

const CREDENTIALS: readonly CredentialRow[] = [
  {
    credential_no: 'CR-2026-001',
    credential_type: 'APIV3_KEY',
    channel_code: 'WXPAY',
    channel_name: '微信支付',
    source_no: 'A-001',
    serial_mask: '5A3E****88C1',
    expire_date: '2027-02-11',
    status: 'ACTIVE',
    version: 3,
    active: true,
    reauth_needed: false
  },
  {
    credential_no: 'CR-2026-002',
    credential_type: 'PLATFORM_CERT',
    channel_code: 'WXPAY',
    channel_name: '微信支付',
    source_no: 'A-002',
    serial_mask: '77B2****31D9',
    expire_date: '2026-12-12',
    status: 'EXPIRING',
    version: 2,
    active: true,
    reauth_needed: true
  },
  {
    credential_no: 'CR-2026-003',
    credential_type: 'APPAUTH_TOKEN',
    channel_code: 'ALIPAY',
    channel_name: '支付宝',
    source_no: 'A-Z001',
    serial_mask: '2026****9f3c',
    expire_date: '2027-05-09',
    status: 'ACTIVE',
    version: 1,
    active: true,
    reauth_needed: false
  },
  {
    credential_no: 'CR-2026-004',
    credential_type: 'PLATFORM_CERT',
    channel_code: 'UNIONPAY',
    channel_name: '银联·银行',
    source_no: 'F-001',
    serial_mask: 'C1D4****7A02',
    expire_date: '2026-12-26',
    status: 'EXPIRING',
    version: 1,
    active: true,
    reauth_needed: true
  },
  {
    credential_no: 'CR-2026-005',
    credential_type: 'APIV3_KEY',
    channel_code: 'WXPAY',
    channel_name: '微信支付',
    source_no: 'C-001',
    serial_mask: '99AA****12B7',
    // 已过期就必须是过去的日期：状态与到期日不能互相矛盾，
    // 否则页面会同时显示"已过期"和"距到期 5 天"，这是最容易被信任的数据错误。
    expire_date: '2026-11-14',
    status: 'EXPIRED',
    version: 1,
    active: false,
    reauth_needed: true
  }
]

// ------------------------------------------------------------------ 进件与映射台账（§4.13.5）

interface MappingRow {
  readonly mapping_no: string
  readonly mch_no: string
  readonly mch_name: string
  readonly sp_name: string
  readonly channel_name: string
  readonly source_no: string
  readonly sub_mch_id: string
  readonly apply_no: string
  readonly bound_at: string
  readonly receipt_no: string | null
}

const MAPPINGS: readonly MappingRow[] = MERCHANTS.map((mch, index) => {
  const sp = SERVICE_PROVIDERS.find((item) => item.sp_no === mch.sp_no)
  return {
    mapping_no: `MAP-${String(index + 1).padStart(3, '0')}`,
    mch_no: mch.mch_no,
    mch_name: mch.mch_name,
    sp_name: sp?.sp_name ?? '—',
    channel_name: mch.channel_code === 'ALIPAY' ? '支付宝' : mch.channel_code === 'UNIONPAY' ? '银联·银行' : '微信支付',
    source_no: mch.source_no,
    // 子商户号必须与商户号一一对应；用平台号代替会被拒（AUD-03）。
    sub_mch_id: `10${mch.mch_no.replace(/\D/g, '').slice(-8)}`,
    apply_no: mch.apply_no ?? '—',
    bound_at: mch.created_at,
    receipt_no: mch.apply_status === 'APPROVED' ? `RCPT${mch.mch_no.slice(-6)}` : null
  }
})

// ------------------------------------------------------------------ 商户资质台账（§6.12）

interface QualificationRow {
  readonly qual_no: string
  readonly mch_no: string
  readonly mch_name: string
  readonly qual_type: string
  readonly qual_name: string
  readonly cert_no: string
  readonly issuer: string
  readonly valid_from: string
  readonly valid_to: string
  readonly annual_check: string
  readonly status: string
  readonly version: number
  readonly category_required: boolean
}

const QUALIFICATIONS: readonly QualificationRow[] = [
  {
    qual_no: 'QU2026001',
    mch_no: 'M202600001',
    mch_name: '张三火锅店',
    qual_type: 'BUSINESS_LICENSE',
    qual_name: '营业执照',
    cert_no: '91110105MA01AB2C3D',
    issuer: '北京市朝阳区市场监督管理局',
    valid_from: '2020-03-12',
    valid_to: '2040-03-11',
    annual_check: 'PASSED',
    status: 'VALID',
    version: 2,
    category_required: true
  },
  {
    qual_no: 'QU2026002',
    mch_no: 'M202600001',
    mch_name: '张三火锅店',
    qual_type: 'FOOD_LICENSE',
    qual_name: '食品经营许可证',
    cert_no: 'JY11101050012345',
    issuer: '北京市朝阳区市场监督管理局',
    valid_from: '2023-06-01',
    valid_to: '2026-12-25',
    annual_check: 'PENDING',
    status: 'EXPIRING',
    version: 1,
    category_required: true
  },
  {
    qual_no: 'QU2026003',
    mch_no: 'M202600002',
    mch_name: '李四奶茶店',
    qual_type: 'FOOD_LICENSE',
    qual_name: '食品经营许可证',
    cert_no: 'JY11101050067890',
    issuer: '北京市朝阳区市场监督管理局',
    valid_from: '2024-08-01',
    valid_to: '2027-08-01',
    annual_check: 'PASSED',
    status: 'VALID',
    version: 1,
    category_required: true
  },
  {
    qual_no: 'QU2026004',
    mch_no: 'M202600003',
    mch_name: '王五便利店',
    qual_type: 'BUSINESS_LICENSE',
    qual_name: '营业执照',
    cert_no: '91310115MA1K9X8Y7Z',
    issuer: '上海市市场监督管理局',
    valid_from: '2021-11-20',
    valid_to: '2026-11-19',
    annual_check: 'OVERDUE',
    status: 'EXPIRED',
    version: 1,
    category_required: true
  }
]

// ------------------------------------------------------------------ 接口配置（§4.13.7）

const INTEGRATION_ITEMS = [
  { item_no: 'IT-01', channel_code: 'WXPAY', item: '统一下单（JSAPI/QR）', env: 'PROD', status: 'PASSED', owner: '支付研发' },
  { item_no: 'IT-02', channel_code: 'WXPAY', item: '订单查询与关单', env: 'PROD', status: 'PASSED', owner: '支付研发' },
  { item_no: 'IT-03', channel_code: 'WXPAY', item: '退款与退款查询', env: 'PROD', status: 'PASSED', owner: '支付研发' },
  { item_no: 'IT-04', channel_code: 'WXPAY', item: '回调验签与幂等', env: 'PROD', status: 'PASSED', owner: '支付研发' },
  { item_no: 'IT-05', channel_code: 'WXPAY', item: '对账单下载（T+1）', env: 'PROD', status: 'TESTING', owner: '对账研发' },
  { item_no: 'IT-06', channel_code: 'ALIPAY', item: '统一下单（当面付）', env: 'PROD', status: 'PASSED', owner: '支付研发' },
  { item_no: 'IT-07', channel_code: 'ALIPAY', item: 'ISV 授权令牌刷新', env: 'PROD', status: 'TESTING', owner: '支付研发' },
  { item_no: 'IT-08', channel_code: 'UNIONPAY', item: '消费撤销 / 退货分流', env: 'SANDBOX', status: 'PENDING', owner: '支付研发' },
  { item_no: 'IT-09', channel_code: 'UNIONPAY', item: '加密公钥并行期切换', env: 'SANDBOX', status: 'PENDING', owner: '安全组' },
  { item_no: 'IT-10', channel_code: 'DCEP', item: '数币被扫 / 主扫', env: 'SANDBOX', status: 'PENDING', owner: '支付研发' }
]

// 统一导出中心（§3.12.3）：后端无任务列表端点，不再造 EXPORT_TASKS 假数据；
// 提交走 routes.ts 的 9 条按域真实端点，列表由前端做归因空态。

export const opExtFixtureRoutes: readonly FixtureRoute[] = [
  // -------------------------------------------------- 停用作业链
  {
    method: 'GET',
    path: '/v1/admin/deactivate/orders',
    handler: (request) => {
      const rows = DEACTIVATE_ORDERS.filter(
        (row) =>
          matchEnum(request.query.get('status'), row.status) &&
          matchEnum(request.query.get('subject_type'), row.subject_type) &&
          matchKeyword(request.query.get('keyword'), row.subject_name, row.subject_no)
      )
      return ok(pageOf(rows, request.query))
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/deactivate/orders/detail',
    handler: (request) => {
      const found = DEACTIVATE_ORDERS.find(
        (row) => row.order_no === request.query.get('order_no')
      )
      if (!found) return notFound('停用单不存在')
      return ok({
        ...found,
        steps: DEACTIVATE_STEPS.map((code, index) => ({
          step_no: index + 1,
          step_code: code,
          done: index < found.current_step,
          current: index === found.current_step - 1
        })),
        // 需求 §5.5：停用后四项能力仍必须可用。
        preserved: [
          { key: 'REFUND', label: '退款' },
          { key: 'RECON', label: '对账' },
          { key: 'QUERY', label: '查询' },
          { key: 'SETTLE', label: '结算' }
        ]
      })
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/deactivate/orders/items',
    handler: (request) => {
      const orderNo = request.query.get('order_no')
      const order = DEACTIVATE_ORDERS.find((row) => row.order_no === orderNo)
      if (!order) return notFound('停用单不存在')
      // 在途逐笔清单：停用前必须逐笔确认。
      const items = Array.from({ length: order.in_transit_count }, (_v, index) => ({
        item_no: `${orderNo}-IT${index + 1}`,
        pay_no: `P2026120817000${index + 1}`,
        mch_no: order.subject_no,
        amount_fen: Math.round(order.in_transit_amount_fen / Math.max(1, order.in_transit_count)),
        amount_display: formatFen(
          Math.round(order.in_transit_amount_fen / Math.max(1, order.in_transit_count))
        ),
        status: 'PROCESSING',
        created_at: minutesAgo(60 + index * 20),
        confirmed: false
      }))
      return ok(items)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/deactivate/orders/advance',
    handler: (request) => {
      const body = request.body as
        | { order_no?: string; target_step?: string; note?: string }
        | null
      if (!body?.order_no || !body.target_step) return rejected('停用单号与目标步骤必填')
      const found = DEACTIVATE_ORDERS.find((row) => row.order_no === body.order_no)
      if (!found) return notFound('停用单不存在')
      if (found.status !== 'PENDING') return rejected('该停用单已执行，不能再次推进')
      return ok({ order_no: body.order_no, step_code: body.target_step, status: 'PENDING' })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/deactivate/orders/approve',
    handler: (request) => {
      const body = request.body as { order_no?: string; decision?: string } | null
      if (!body?.order_no || !body.decision) return rejected('停用单号与结论必填')
      const found = DEACTIVATE_ORDERS.find((row) => row.order_no === body.order_no)
      if (!found) return notFound('停用单不存在')
      // 需求 §5.5：审批通过才改状态；在途未确认不得执行。
      if (body.decision === 'APPROVE' && found.in_transit_count > 0) {
        return rejected(`仍有 ${found.in_transit_count} 笔在途未确认，不能执行停用`)
      }
      return ok({
        order_no: body.order_no,
        status: body.decision === 'APPROVE' ? 'EXECUTED' : 'REJECTED',
        approved_by: 'admin'
      })
    }
  },

  // -------------------------------------------------- 授权令牌与证书台账
  {
    method: 'GET',
    path: '/v1/admin/source/credential/list',
    handler: (request) => {
      const rows = CREDENTIALS.filter(
        (row) =>
          matchEnum(request.query.get('channel_code'), row.channel_code) &&
          matchEnum(request.query.get('status'), row.status)
      )
      return ok(rows)
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/source/credential/expiring',
    handler: () => {
      // 30/15/7 天预警：按到期日筛选（fixtures 给固定集合）。
      const rows = CREDENTIALS.filter((row) => row.reauth_needed)
      return ok(rows)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/source/credential',
    handler: (request) => {
      const body = request.body as
        | { channel_code?: string; source_no?: string; credential_type?: string; secret?: string }
        | null
      if (!body?.channel_code || !body.source_no) return rejected('渠道与号源必填')
      if (!body.credential_type) return rejected('凭证类型必填')
      if (!body.secret || body.secret.trim().length < 8) {
        return rejected('密钥/证书内容至少 8 位')
      }
      // 需求 §4.12：凭证只写不读，返回只给末 4 位。
      return ok({
        credential_no: 'CR-2026-099',
        credential_type: body.credential_type,
        source_no: body.source_no,
        serial_mask: `****${body.secret.slice(-4)}`,
        status: 'PENDING_ACTIVATE',
        version: 1,
        notice: '新凭证已写入并加密存储，激活后生效，旧凭证进入退役期'
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/source/credential/activate',
    handler: (request) => {
      const body = request.body as { credential_no?: string } | null
      if (!body?.credential_no) return rejected('凭证编号必填')
      const found = CREDENTIALS.find((row) => row.credential_no === body.credential_no)
      if (!found) return notFound('凭证不存在')
      return ok({ ...found, status: 'ACTIVE', active: true, reauth_needed: false })
    }
  },

  // -------------------------------------------------- 进件与映射台账
  {
    method: 'GET',
    path: '/v1/admin/channel/mappings',
    handler: (request) => {
      const rows = MAPPINGS.filter(
        (row) =>
          matchKeyword(request.query.get('keyword'), row.mch_name, row.sub_mch_id) &&
          matchEnum(request.query.get('channel_name'), row.channel_name)
      )
      return ok(pageOf(rows, request.query))
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/kyc/list',
    handler: (request) => {
      const rows = QUALIFICATIONS.filter(
        (row) =>
          matchEnum(request.query.get('status'), row.status) &&
          matchKeyword(request.query.get('keyword'), row.mch_name, row.cert_no)
      )
      return ok(rows)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/kyc/submit',
    handler: (request) => {
      const body = request.body as
        | { mch_no?: string; qual_type?: string; cert_no?: string; valid_to?: string }
        | null
      if (!body?.mch_no || !body.qual_type) return rejected('商户与资质类型必填')
      if (!body.cert_no) return rejected('证号必填')
      if (!body.valid_to) return rejected('有效期必填')
      return ok({ qual_no: 'QU2026999', status: 'PENDING_REVIEW' })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/kyc/approve',
    handler: (request) => {
      const body = request.body as { qual_no?: string } | null
      if (!body?.qual_no) return rejected('资质编号必填')
      const found = QUALIFICATIONS.find((row) => row.qual_no === body.qual_no)
      if (!found) return notFound('资质不存在')
      return ok({ ...found, status: 'VALID' })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/kyc/reject',
    handler: (request) => {
      const body = request.body as { qual_no?: string; reason?: string } | null
      if (!body?.qual_no) return rejected('资质编号必填')
      if (!body.reason || body.reason.trim().length < 2) return rejected('驳回原因至少 2 个字')
      return ok({ qual_no: body.qual_no, status: 'REJECTED', reason: body.reason })
    }
  },

  // -------------------------------------------------- 接口配置与联调清单
  {
    method: 'GET',
    path: '/v1/admin/channel/integration',
    handler: (request) => {
      const rows = INTEGRATION_ITEMS.filter(
        (row) =>
          matchEnum(request.query.get('channel_code'), row.channel_code) &&
          matchEnum(request.query.get('status'), row.status)
      )
      return ok(rows)
    }
  },
  {
    method: 'GET',
    path: '/v1/admin/source/param',
    handler: (request) => {
      const no = request.query.get('source_no')
      const source = SOURCES.find((row) => row.source_no === no)
      if (!source) return notFound('号源不存在')
      // 需求 §4.10.1：接口配置只读展示 + 变更走审批。
      return ok({
        source_no: source.source_no,
        sp_mch_no: '1900008888',
        key_mask: '****8f2c',
        cert_mask: '****88C1',
        cert_expire_at: source.cert_expire_date,
        notify_url: 'https://pay.example.com/v1/callback/wxpay',
        timeout_ms: 8000,
        retry_times: 3,
        close_minutes: 5,
        param_version: 'v2026.10',
        last_modified_by: 'ops.wang',
        last_modified_at: daysAgo(4),
        readonly: true
      })
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/source/param',
    handler: (request) => {
      const body = request.body as { source_no?: string; notify_url?: string } | null
      if (!body?.source_no) return rejected('号源必填')
      // 需求 08 §4.1：回调必须 HTTPS，否则拒绝保存并给具体原因。
      if (body.notify_url && !body.notify_url.startsWith('https://')) {
        return rejected('回调地址必须使用 HTTPS')
      }
      return ok({ source_no: body.source_no, status: 'PENDING_APPROVAL', notice: '变更已提交审批，审批通过后生效' })
    }
  },

  // 统一导出中心：后端无 GET /export/tasks 列表端点（A4 已做归因空态）。
  // 这里不再伪造任务列表；导出提交走 routes.ts 的 9 条按域真实端点。
]

export { DEACTIVATE_STEPS }
