import type { FixtureResult, FixtureRoute } from '@pos-web/request'

/**
 * 白标与域名 fixtures。
 *
 * ## 白标是什么
 *
 * 让商户/服务商用**自己的域名**访问收银台与对账页，而不是平台域名。
 * 例如 `pay.example.com` 换成 `pay.merchant-x.com`。
 *
 * ## 为什么"验证 TXT 记录"是白标的核心
 *
 * 域名归属必须证明：如果谁都能填一个域名，任何人都能把别人的域名指向自己的收银台
 * （钓鱼的经典做法）。所以流程是：
 *   填域名 → 平台给一个 TXT 记录 → 域名所有者在 DNS 里加这条 TXT → 平台读到才算通过
 *
 * 只验证"域名能访问"是不够的：那只能证明域名指向了这里，不能证明域名是申请者的。
 */

const ok = (data: unknown): FixtureResult => ({ data })
const rejected = (message: string): FixtureResult => ({
  code: '10100002',
  message,
  httpStatus: 400
})

export interface WhitelabelRow {
  readonly domain: string
  /** `CASHIER`（收银台）/ `PORTAL`（商户门户）/ `API`（接口域名）。 */
  readonly domain_type: string
  readonly cert_expire_at: string
  /** PENDING / ACTIVE / FAILED / DISABLED —— 显示走字典 `whitelabelStatus`。 */
  readonly status: string
  readonly brand_title: string
  readonly logo_url: string
  /** 平台下发的验证记录名（如 `_pay-verify`），申请者要把它加成 TXT。 */
  readonly txt_record_name: string
  /** TXT 记录的值（平台给的随机串）。 */
  readonly txt_record_value: string
  readonly created_at: string
}

const DOMAINS = new Map<string, WhitelabelRow>()

const SEED: readonly WhitelabelRow[] = [
  {
    domain: 'pay.example.com',
    domain_type: 'CASHIER',
    cert_expire_at: '2027-03-15',
    status: 'ACTIVE',
    brand_title: '示例支付收银台',
    logo_url: 'https://pay.example.com/logo.png',
    txt_record_name: '_pay-verify',
    txt_record_value: 'verify-8f2a6c1d',
    created_at: '2026-10-01 09:00:00'
  },
  {
    domain: 'merchant-a.example.com',
    domain_type: 'PORTAL',
    cert_expire_at: '2026-12-31',
    status: 'PENDING',
    brand_title: 'A 商户门户',
    logo_url: '',
    txt_record_name: '_pay-verify',
    txt_record_value: 'verify-3b7c9e2f',
    created_at: '2026-11-18 14:20:00'
  },
  {
    domain: 'api.merchant-b.com',
    domain_type: 'API',
    cert_expire_at: '2027-01-20',
    status: 'FAILED',
    brand_title: 'B 商户接口域名',
    logo_url: '',
    txt_record_name: '_pay-verify',
    txt_record_value: 'verify-c1d4e5a6',
    created_at: '2026-11-25 11:05:00'
  },
  {
    domain: 'old.example.com',
    domain_type: 'CASHIER',
    cert_expire_at: '2026-05-01',
    status: 'DISABLED',
    brand_title: '旧收银台（已停用）',
    logo_url: '',
    txt_record_name: '_pay-verify',
    txt_record_value: 'verify-7a8b9c0d',
    created_at: '2026-06-10 08:30:00'
  }
]
for (const row of SEED) DOMAINS.set(row.domain, { ...row })

export function whitelabelRows(): readonly WhitelabelRow[] {
  return [...DOMAINS.values()].sort((a, b) => b.created_at.localeCompare(a.created_at))
}

/**
 * 确定性短散列（8 位十六进制）。
 * 不是安全用途 —— 只为"同一个域名每次算出同一个值"。
 */
function hashOf(input: string): string {
  let h = 2166136261
  for (let i = 0; i < input.length; i += 1) {
    h ^= input.charCodeAt(i)
    h = Math.imul(h, 16777619)
  }
  return (h >>> 0).toString(16).padStart(8, '0')
}

/** 域名格式的粗校验：小写字母数字与连字符，不能带协议与路径。 */
function validateDomain(domain: string): string | null {
  if (!domain) return '域名必填'
  if (/^https?:\/\//i.test(domain)) return '域名不要带 http(s):// 前缀，只填主机名'
  if (domain.includes('/')) return '域名不能包含路径'
  if (!/^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$/.test(domain)) {
    return '域名格式不正确（需为小写字母、数字与连字符，至少包含一个点）'
  }
  return null
}

export const whitelabelFixtureRoutes: readonly FixtureRoute[] = [
  {
    method: 'GET',
    path: '/v1/admin/whitelabel/list',
    handler: (request) => {
      const keyword = (request.query.get('keyword') ?? '').trim().toLowerCase()
      const status = request.query.get('status')
      const rows = whitelabelRows().filter((row) => {
        if (status && row.status !== status) return false
        if (!keyword) return true
        return row.domain.includes(keyword) || row.brand_title.toLowerCase().includes(keyword)
      })
      return ok(rows)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/whitelabel/save',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      if (!body) return rejected('请求体为空')
      const domain = String(body['domain'] ?? '').trim().toLowerCase()
      const error = validateDomain(domain)
      if (error) return rejected(error)

      const existing = DOMAINS.get(domain)
      const brandTitle = String(body['brand_title'] ?? '').trim()
      const logoUrl = String(body['logo_url'] ?? '').trim()
      if (logoUrl && !/^https:\/\//.test(logoUrl)) {
        return rejected('Logo 地址必须以 https:// 开头（收银台是 https 页面，混合内容会被浏览器拦）')
      }

      /*
       * 新建域名一定是「待验证」状态 —— 无论前端传什么。
       * 域名归属没证明之前不允许 ACTIVE，否则谁都能写一个域名就上线。
       */
      const status = existing ? existing.status : 'PENDING'
      DOMAINS.set(domain, {
        domain,
        domain_type: String(body['domain_type'] ?? 'CASHIER'),
        cert_expire_at: String(body['cert_expire_at'] ?? ''),
        status,
        brand_title: brandTitle || (existing?.brand_title ?? ''),
        logo_url: logoUrl || (existing?.logo_url ?? ''),
        txt_record_name: existing?.txt_record_name ?? '_pay-verify',
        /*
         * TXT 记录值**确定性**生成（不用随机）：
         * fixture 要可复现，否则每次刷新拿到的值都不一样，截图与快照都会飘。
         * 用域名字符的简单散列即可 —— 这里只需要"看起来是个随机串"，不需要密码学强度。
         */
        txt_record_value: existing?.txt_record_value ?? `verify-${hashOf(domain)}`,
        created_at: existing?.created_at ?? new Date().toISOString().slice(0, 19).replace('T', ' ')
      })
      return ok(DOMAINS.get(domain))
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/whitelabel/verify',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      const domain = String(body?.['domain'] ?? '').trim().toLowerCase()
      const row = DOMAINS.get(domain)
      if (!row) return rejected('白标域名不存在')

      /*
       * 模拟 DNS 校验结果：这是 fixture，真实环境要去读 DNS。
       *
       * 用域名本身是否能被"解析到正确值"来判断 —— 这里约定：
       * `merchant-a.example.com` 故意做成验证不通过（演示失败态），
       * 其余域名视为通过。这样页面同时能看到 PENDING → ACTIVE 与 PENDING → FAILED 两条路。
       */
      const pass = domain !== 'merchant-a.example.com'
      const next: WhitelabelRow = { ...row, status: pass ? 'ACTIVE' : 'FAILED' }
      DOMAINS.set(domain, next)
      if (!pass) {
        return rejected(
          `未读到 TXT 记录（${row.txt_record_name} = ${row.txt_record_value}）。请检查 DNS 解析后重试。`
        )
      }
      return ok(next)
    }
  },
  {
    method: 'POST',
    path: '/v1/admin/whitelabel/status',
    handler: (request) => {
      const body = request.body as Record<string, unknown> | null
      const domain = String(body?.['domain'] ?? '').trim().toLowerCase()
      const row = DOMAINS.get(domain)
      if (!row) return rejected('白标域名不存在')
      const enabled = Boolean(body?.['enabled'])
      /*
       * 只有验证通过的域名才能启用 —— 否则等于给一个"没证明归属"的域名开服务。
       */
      if (enabled && row.status !== 'ACTIVE' && row.status !== 'DISABLED') {
        return rejected('域名尚未通过 TXT 验证，不能启用')
      }
      DOMAINS.set(domain, { ...row, status: enabled ? 'ACTIVE' : 'DISABLED' })
      return ok(DOMAINS.get(domain))
    }
  }
]
