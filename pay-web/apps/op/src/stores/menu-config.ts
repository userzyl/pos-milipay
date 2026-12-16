/**
 * 多端菜单配置（平台治理 → 配置与运维 → 多端菜单配置）的数据层。
 *
 * ## 数据来源
 *
 * 三端菜单基线来自各端 `app-config.ts` 的真实菜单结构（sp/mch/dm），
 * 不是演示假数据。这里把它摊平成可勾选的条目：
 *   - depth 0 = 一级菜单，1 = 分组，2 = 可路由的叶子页面；
 *   - key 用 `端:原 key` 保证跨端唯一（三端都有 home / profile）；
 *   - 权限码原样保留，供「按权限码维度」查看与核对。
 *
 * ## 为什么写 localStorage 而不是 fixture
 *
 * fixtures 目录是冻结验收面，不能塞演示数据；而菜单开放状态属于
 * 平台运行期配置，本来就该落库。真后端未接之前，用 localStorage
 * 承载「保存后刷新仍在」的语义，接口契约与 dict-admin 一致：
 * 将来只需把 persistClosed/loadClosed 换成 HTTP 调用，页面不用改。
 */
export type MenuConfigEnd = 'sp' | 'mch' | 'dm'

export interface MenuConfigEntry {
  readonly key: string
  readonly end: MenuConfigEnd
  readonly depth: number
  readonly label: string
  readonly path: string | null
  readonly permission: string | null
}

export interface MenuConfigAudit {
  readonly at: string
  readonly operator: string
  readonly scope: string
  readonly summary: string
}

export const END_OPTIONS: readonly { key: MenuConfigEnd; label: string }[] = [
  { key: 'sp', label: '服务商' },
  { key: 'mch', label: '商户' },
  { key: 'dm', label: '直连商户' }
]

export const END_LABEL: Readonly<Record<MenuConfigEnd, string>> = {
  sp: '服务商',
  mch: '商户',
  dm: '直连商户'
}

interface EntrySeed {
  readonly key: string
  readonly label: string
  readonly depth: number
  readonly path?: string
  readonly permission?: string
}

function build(end: MenuConfigEnd, seeds: readonly EntrySeed[]): MenuConfigEntry[] {
  return seeds.map((seed) => ({
    key: `${end}:${seed.key}`,
    end,
    depth: seed.depth,
    label: seed.label,
    path: seed.path ?? null,
    permission: seed.permission ?? null
  }))
}

/** 服务商端：与 apps/sp/src/app-config.ts 的 menu 一一对应。 */
const SP_ENTRIES = build('sp', [
  { key: 'home', label: '首页', depth: 0, path: '/partner/home', permission: 'sp.home.read' },
  { key: 'merchant', label: '商户经营', depth: 0 },
  { key: 'mch-group', label: '商户与进件', depth: 1 },
  { key: 'merchants', label: '名下商户', depth: 2, path: '/partner/merchants', permission: 'sp.merchant.read' },
  { key: 'deactivate', label: '商户停用申请', depth: 2, path: '/partner/merchant-deactivate', permission: 'sp.merchant.deactivate' },
  { key: 'qualifications', label: '资质台账', depth: 2, path: '/partner/qualifications', permission: 'sp.qualification.read' },
  { key: 'source-group', label: '号源与路由', depth: 1 },
  { key: 'sources', label: '我的号源', depth: 2, path: '/partner/sources', permission: 'sp.source.read' },
  { key: 'source-alloc', label: '号源分配', depth: 2, path: '/partner/source-allocation', permission: 'sp.source.alloc' },
  { key: 'route', label: '路由可见范围', depth: 2, path: '/partner/route-view', permission: 'sp.route.view' },
  { key: 'finance', label: '分润与结算', depth: 0 },
  { key: 'profit-group', label: '分润', depth: 1 },
  { key: 'profits', label: '分润账单', depth: 2, path: '/partner/profit', permission: 'sp.profit.read' },
  { key: 'rate', label: '商户费率', depth: 2, path: '/partner/rate', permission: 'sp.rate.read' },
  { key: 'settle-group', label: '结算与票据', depth: 1 },
  { key: 'settlements', label: '结算单', depth: 2, path: '/partner/settlements', permission: 'sp.settlement.read' },
  { key: 'invoices', label: '发票', depth: 2, path: '/partner/invoices', permission: 'sp.invoice.read' },
  { key: 'support', label: '组织与支持', depth: 0 },
  { key: 'org-group', label: '组织与权限', depth: 1 },
  { key: 'staff', label: '子账号与角色', depth: 2, path: '/partner/staff', permission: 'sp.staff.read' },
  { key: 'channel-auth', label: '渠道授权状态', depth: 2, path: '/partner/channel-auth', permission: 'sp.channelauth.read' },
  { key: 'service-group', label: '商务与支持', depth: 1 },
  { key: 'agents', label: '代理与推广员', depth: 2, path: '/partner/agents', permission: 'sp.agent.read' },
  { key: 'trial', label: '试用与转正', depth: 2, path: '/partner/trial', permission: 'sp.trial.read' },
  { key: 'tickets', label: '公告与工单', depth: 2, path: '/partner/tickets', permission: 'sp.ticket.read' },
  { key: 'profile', label: '服务商资料', depth: 2, path: '/partner/profile', permission: 'sp.profile.self.read' }
])

/** 商户端：与 apps/mch/src/app-config.ts 的 menu 一一对应。 */
const MCH_ENTRIES = build('mch', [
  { key: 'home', label: '首页', depth: 0, path: '/mch/home', permission: 'mch.home.read' },
  { key: 'trade', label: '交易与资金', depth: 0 },
  { key: 'trade-group', label: '交易', depth: 1 },
  { key: 'trades', label: '交易查询', depth: 2, path: '/mch/trades', permission: 'mch.trade.read' },
  { key: 'refunds', label: '退款', depth: 2, path: '/mch/refunds', permission: 'mch.refund.read' },
  { key: 'finance-group', label: '财务', depth: 1 },
  { key: 'settlements', label: '结算记录', depth: 2, path: '/mch/settlements', permission: 'mch.settlement.read' },
  { key: 'recon', label: '对账', depth: 2, path: '/mch/recon', permission: 'mch.recon.read' },
  { key: 'invoices', label: '发票', depth: 2, path: '/mch/invoices', permission: 'mch.invoice.read' },
  { key: 'operation', label: '门店与设备', depth: 0 },
  { key: 'store-group', label: '门店与终端', depth: 1 },
  { key: 'stores', label: '门店资料', depth: 2, path: '/mch/stores', permission: 'mch.store.read' },
  { key: 'terminals', label: '终端状态', depth: 2, path: '/mch/terminals', permission: 'mch.terminal.read' },
  { key: 'qrcodes', label: '收款码', depth: 2, path: '/mch/qrcodes', permission: 'mch.qr.read' },
  { key: 'staff-group', label: '人员', depth: 1 },
  { key: 'staff', label: '员工账号', depth: 2, path: '/mch/staff', permission: 'mch.staff.read' },
  { key: 'risk', label: '风险与合规', depth: 0 },
  { key: 'compliance-group', label: '合规', depth: 1 },
  { key: 'risk-page', label: '风险处置', depth: 2, path: '/mch/risk', permission: 'mch.risk.read' },
  { key: 'qualifications', label: '资质台账', depth: 2, path: '/mch/qualifications', permission: 'mch.qualification.read' },
  { key: 'integration', label: '应用与支持', depth: 0 },
  { key: 'app-group', label: '应用与资料', depth: 1 },
  { key: 'apps', label: '应用与对接', depth: 2, path: '/mch/apps', permission: 'mch.app.read' },
  { key: 'profile', label: '商户资料', depth: 2, path: '/mch/profile', permission: 'mch.profile.read' },
  { key: 'help-group', label: '支持', depth: 1 },
  { key: 'help', label: '公告与帮助', depth: 2, path: '/mch/help', permission: 'mch.ticket.read' }
])

/** 直连商户端：与 apps/dm/src/app-config.ts 的 menu 一一对应。 */
const DM_ENTRIES = build('dm', [
  { key: 'home', label: '首页', depth: 0, path: '/dm/home', permission: 'dm.home.read' },
  { key: 'trade', label: '交易与资金', depth: 0 },
  { key: 'trade-group', label: '交易与结算', depth: 1 },
  { key: 'trades', label: '交易查询', depth: 2, path: '/dm/trades', permission: 'dm.trade.read' },
  { key: 'settlements', label: '结算记录', depth: 2, path: '/dm/settlements', permission: 'dm.settlement.read' },
  { key: 'recon', label: '对账与差异', depth: 2, path: '/dm/recon', permission: 'dm.settlement.read' },
  { key: 'settle-group', label: '结算配置', depth: 1 },
  { key: 'settle-config', label: '门店与独立结算', depth: 2, path: '/dm/settle-config', permission: 'dm.settlement.read' },
  { key: 'capability', label: '签约与能力', depth: 0 },
  { key: 'cap-group', label: '签约与能力', depth: 1 },
  { key: 'channel-sign', label: '渠道签约关系', depth: 2, path: '/dm/channel-sign', permission: 'dm.profile.read' },
  { key: 'combine', label: '合单能力', depth: 2, path: '/dm/combine', permission: 'dm.profile.read' },
  { key: 'integration', label: '应用与资料', depth: 0 },
  { key: 'app-group', label: '应用与资料', depth: 1 },
  { key: 'apps', label: '应用与对接', depth: 2, path: '/dm/apps', permission: 'dm.app.read' },
  { key: 'profile', label: '商户资料', depth: 2, path: '/dm/profile', permission: 'dm.profile.read' }
])

export const BASE_MENU_ENTRIES: readonly MenuConfigEntry[] = [
  ...SP_ENTRIES,
  ...MCH_ENTRIES,
  ...DM_ENTRIES
]

const CLOSED_KEY = 'pos-op.menu-config.closed.v1'
const AUDIT_KEY = 'pos-op.menu-config.audits.v1'

/** 只认基线里存在的 key，防止旧缓存/手改 localStorage 污染状态。 */
function validKeys(value: unknown): string[] {
  if (!Array.isArray(value)) return []
  const known = new Set(BASE_MENU_ENTRIES.map((entry) => entry.key))
  return value.filter((item): item is string => typeof item === 'string' && known.has(item))
}

/** 读取「已停用」的菜单 key；默认全开。 */
export function loadClosed(): Set<string> {
  try {
    const raw = localStorage.getItem(CLOSED_KEY)
    return new Set(raw ? validKeys(JSON.parse(raw)) : [])
  } catch {
    return new Set()
  }
}

/** 写入「已停用」的菜单 key。 */
export function persistClosed(keys: ReadonlySet<string>): void {
  try {
    localStorage.setItem(CLOSED_KEY, JSON.stringify(validKeys([...keys])))
  } catch {
    // 隐私模式 / 存储配额不足时静默降级：当前会话内状态仍然有效
  }
}

/** 读取变更留痕，最近一次在前。 */
export function loadAudits(): MenuConfigAudit[] {
  try {
    const raw = localStorage.getItem(AUDIT_KEY)
    const parsed = raw ? JSON.parse(raw) : []
    if (!Array.isArray(parsed)) return []
    return parsed.filter((item): item is MenuConfigAudit => {
      if (item === null || typeof item !== 'object') return false
      const row = item as Record<string, unknown>
      return (
        typeof row['at'] === 'string' &&
        typeof row['operator'] === 'string' &&
        typeof row['scope'] === 'string' &&
        typeof row['summary'] === 'string'
      )
    })
  } catch {
    return []
  }
}

export function persistAudits(items: readonly MenuConfigAudit[]): void {
  try {
    localStorage.setItem(AUDIT_KEY, JSON.stringify(items.slice(0, 20)))
  } catch {
    // 同 persistClosed
  }
}

/** 把某端的「保存前 → 保存后」差异写成一句中文摘要。 */
export function describeChanges(
  before: ReadonlySet<string>,
  after: ReadonlySet<string>
): string[] {
  const parts: string[] = []
  for (const option of END_OPTIONS) {
    const entries = BASE_MENU_ENTRIES.filter((entry) => entry.end === option.key)
    const opened = entries.filter((entry) => before.has(entry.key) && !after.has(entry.key))
    const closed = entries.filter((entry) => !before.has(entry.key) && after.has(entry.key))
    if (opened.length === 0 && closed.length === 0) continue
    const brief = (list: readonly MenuConfigEntry[]): string => {
      const names = list.slice(0, 3).map((entry) => entry.label).join('、')
      return list.length > 3 ? `${names} 等 ${list.length} 项` : names
    }
    const detail: string[] = []
    if (opened.length > 0) detail.push(`开放 ${brief(opened)}`)
    if (closed.length > 0) detail.push(`停用 ${brief(closed)}`)
    parts.push(`${option.label}端：${detail.join('；')}`)
  }
  return parts
}
