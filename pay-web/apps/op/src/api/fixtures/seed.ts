import { formatFen } from '@pos-web/shared'

/**
 * op 端 fixtures 种子数据（见 docs/前端交付分解与共同基准 §4）。
 *
 * 三条纪律：
 * 1. 金额一律整数分，展示串用 `formatFen` 生成，**不在数据里写死 "¥1,234.56"**；
 * 2. 状态一律用真实枚举（`shared/status.ts` 能查到），不造 `NORMAL` 这类前端臆想值；
 * 3. 数据要能覆盖五态：既有正常数据，也有触发空态/异常态的样本，便于逐页验收。
 */

/** 演示租户：一个平台 + 三个服务商 + 四个间连商户 + 两个直连商户。 */
export const TENANTS = {
  platform: '0',
  spA: 't100',
  spB: 't101',
  spC: 't102',
  mchHotpot: 't200',
  mchMilkTea: 't201',
  mchStore: 't202',
  mchEstate: 't203',
  dmChain: 't300',
  dmBank: 't301'
} as const

const NOW = new Date('2026-12-08T17:30:00+08:00')

/**
 * 固定的「演示当前时刻」。
 *
 * 导出给聚合类 fixtures（如工作台）计算"距到期 N 天"用：
 * 种子里的日期是常量，若用 `Date.now()` 比较，同一份数据今天显示"还有 12 天"、
 * 明天变成"还有 11 天"，截图验收与单测都会漂移。
 */
export const FIXTURE_NOW = NOW

/** 生成「N 分钟前」的 ISO 时间串，避免手写一堆易错的字面量。 */
export function minutesAgo(minutes: number): string {
  return new Date(NOW.getTime() - minutes * 60_000).toISOString()
}

/** 生成「N 天前」。 */
export function daysAgo(days: number): string {
  return new Date(NOW.getTime() - days * 86_400_000).toISOString()
}

/** 生成金额展示串（列表里同时给 fen 与 display，页面优先用 display）。 */
export function money(fen: number): { fen: number; display: string } {
  return { fen, display: formatFen(fen) }
}

// ---------------------------------------------------------------- 渠道

export interface FixtureChannel {
  readonly channel_code: string
  readonly channel_name: string
  readonly channel_type: string
  readonly coop_level: string
  readonly status: string
  readonly sort_no: number
  /** 以下为本轮 §4.10.1 新增列（渠道增删改查）。 */
  readonly access_mode: string
  readonly adapter_ready: boolean
  readonly source_count: number
  readonly online_source_count: number
  readonly success_rate_bp: number
  readonly api_version: string
  readonly cert_expire_date: string
  readonly maintain_window: string
  readonly merchant_no: string | null
  readonly channel_status: 'ONLINE' | 'MAINTAIN' | 'OFFLINE'
}

export const CHANNELS: readonly FixtureChannel[] = [
  {
    channel_code: 'WXPAY',
    channel_name: '微信支付',
    channel_type: 'WECHAT',
    coop_level: 'DIRECT',
    status: 'ENABLED',
    sort_no: 1,
    access_mode: '直签',
    adapter_ready: true,
    source_count: 3,
    online_source_count: 2,
    success_rate_bp: 9942,
    api_version: 'v3-2026.10',
    cert_expire_date: '2027-03-18',
    maintain_window: '每日 03:00–04:00',
    merchant_no: '1900008888',
    channel_status: 'ONLINE'
  },
  {
    channel_code: 'ALIPAY',
    channel_name: '支付宝',
    channel_type: 'ALIPAY',
    coop_level: 'DIRECT',
    status: 'ENABLED',
    sort_no: 2,
    access_mode: '直签',
    adapter_ready: true,
    source_count: 2,
    online_source_count: 2,
    success_rate_bp: 9971,
    api_version: '2026.09',
    cert_expire_date: '2027-06-30',
    maintain_window: '每日 03:30–04:30',
    merchant_no: '2088123456789012',
    channel_status: 'ONLINE'
  },
  {
    channel_code: 'UNIONPAY',
    channel_name: '银联·银行',
    channel_type: 'UNIONPAY',
    coop_level: 'TRANSIT',
    status: 'ENABLED',
    sort_no: 3,
    access_mode: '上游转接',
    adapter_ready: false,
    source_count: 1,
    online_source_count: 1,
    success_rate_bp: 9860,
    api_version: '5.1.0',
    cert_expire_date: '2026-12-26',
    maintain_window: '每周日 02:00–05:00',
    merchant_no: '898110158110001',
    channel_status: 'MAINTAIN'
  },
  {
    channel_code: 'DCEP',
    channel_name: '数字人民币',
    channel_type: 'DCEP',
    coop_level: 'DIRECT',
    status: 'DISABLED',
    sort_no: 4,
    access_mode: '直签',
    adapter_ready: false,
    source_count: 1,
    online_source_count: 0,
    success_rate_bp: 9950,
    api_version: '1.2',
    cert_expire_date: '2027-01-15',
    maintain_window: '未配置',
    merchant_no: null,
    channel_status: 'OFFLINE'
  }
]

// ---------------------------------------------------------------- 服务商

export interface FixtureSp {
  readonly sp_no: string
  readonly tenant_id: string
  readonly sp_name: string
  readonly status: string
  readonly agent_level: number
  readonly parent_sp_no: string | null
  readonly guarantee_amount: number
  readonly contact_mobile_mask: string | null
  readonly credit_code: string
  readonly plan_name: string
  readonly owner_bd: string
  readonly mch_count: number
  readonly online_source_count: number
  readonly deposit_balance_display: string
  readonly todo_count: number
  readonly created_at: string
}

export const SERVICE_PROVIDERS: readonly FixtureSp[] = [
  {
    sp_no: 'SP20260001',
    tenant_id: TENANTS.spA,
    sp_name: 'A 公司（餐饮支付服务）',
    status: 'ACTIVE',
    agent_level: 1,
    parent_sp_no: null,
    guarantee_amount: 5000000,
    contact_mobile_mask: '138****8801',
    credit_code: '91110105MA01AB2C3D',
    plan_name: '标准版',
    owner_bd: '张宸',
    mch_count: 2,
    online_source_count: 2,
    deposit_balance_display: formatFen(5000000),
    todo_count: 1,
    created_at: daysAgo(420)
  },
  {
    sp_no: 'SP20260002',
    tenant_id: TENANTS.spB,
    sp_name: 'B 公司（本地生活）',
    status: 'TRIAL',
    agent_level: 1,
    parent_sp_no: null,
    guarantee_amount: 1000000,
    contact_mobile_mask: '139****2202',
    credit_code: '91310115MA1K9X8Y7Z',
    plan_name: '试用版',
    owner_bd: '李娜',
    mch_count: 1,
    online_source_count: 1,
    deposit_balance_display: formatFen(1000000),
    todo_count: 3,
    created_at: daysAgo(12)
  },
  {
    sp_no: 'SP20260003',
    tenant_id: TENANTS.spC,
    sp_name: 'C 公司（美业连锁）',
    status: 'SUSPENDED',
    agent_level: 2,
    parent_sp_no: 'SP20260001',
    guarantee_amount: 2000000,
    contact_mobile_mask: '137****5503',
    credit_code: '91440300MA5EF6G7H8',
    plan_name: '标准版',
    owner_bd: '张宸',
    mch_count: 1,
    online_source_count: 0,
    deposit_balance_display: formatFen(1500000),
    todo_count: 0,
    created_at: daysAgo(180)
  }
]

// ---------------------------------------------------------------- 商户

export interface FixtureMch {
  readonly mch_no: string
  readonly tenant_id: string
  readonly mch_name: string
  readonly sp_no: string
  readonly entry_mode: string
  readonly category_code: string
  readonly status: string
  readonly risk_level: string
  readonly apply_no: string | null
  readonly apply_step: string | null
  readonly apply_status: string | null
  readonly source_no: string
  readonly channel_code: string
  readonly rate_bp: number
  readonly created_at: string
}

export const MERCHANTS: readonly FixtureMch[] = [
  {
    mch_no: 'M202600001',
    tenant_id: TENANTS.mchHotpot,
    mch_name: '张三火锅店',
    sp_no: 'SP20260001',
    entry_mode: 'INDIRECT',
    category_code: '5812',
    status: 'ACTIVE',
    risk_level: 'LOW',
    apply_no: 'AP20261120001',
    apply_step: 'DONE',
    apply_status: 'APPROVED',
    source_no: 'A-001',
    channel_code: 'WXPAY',
    rate_bp: 38,
    created_at: daysAgo(400)
  },
  {
    mch_no: 'M202600002',
    tenant_id: TENANTS.mchMilkTea,
    mch_name: '李四奶茶店',
    sp_no: 'SP20260001',
    entry_mode: 'INDIRECT',
    category_code: '5814',
    status: 'ACTIVE',
    risk_level: 'MEDIUM',
    apply_no: 'AP20261128002',
    apply_step: 'SCENE_CHECK',
    apply_status: 'PENDING',
    source_no: 'A-002',
    channel_code: 'WXPAY',
    rate_bp: 42,
    created_at: daysAgo(60)
  },
  {
    mch_no: 'M202600003',
    tenant_id: TENANTS.mchStore,
    mch_name: '王五便利店',
    sp_no: 'SP20260002',
    entry_mode: 'INDIRECT',
    category_code: '5411',
    status: 'ACTIVE',
    risk_level: 'LOW',
    apply_no: 'AP20261201003',
    apply_step: 'DONE',
    apply_status: 'APPROVED',
    source_no: 'A-Z001',
    channel_code: 'ALIPAY',
    rate_bp: 35,
    created_at: daysAgo(30)
  },
  {
    mch_no: 'M202600004',
    tenant_id: TENANTS.mchEstate,
    mch_name: '某物业公司',
    sp_no: 'SP20260003',
    entry_mode: 'INDIRECT',
    category_code: '6513',
    status: 'SUSPENDED',
    risk_level: 'HIGH',
    apply_no: 'AP20261015004',
    apply_step: 'DONE',
    apply_status: 'APPROVED',
    source_no: 'F-001',
    channel_code: 'UNIONPAY',
    rate_bp: 60,
    created_at: daysAgo(200)
  }
]

// ---------------------------------------------------------------- 号源

export interface FixtureSource {
  readonly source_no: string
  readonly source_name: string
  /**
   * 区域标签（需求 §3.7 硬约束②）。
   *
   * 号源唯一性 = 「服务商 + 渠道 + 区域标签」。缺了区域就无法表达
   * "同一服务商在同一渠道的不同区域各有一个号源"，而不同区域的收单主体
   * 与税务归属可能不同，混用一个号源会把两地交易记到同一结算主体上。
   */
  readonly region_tag: string
  /**
   * 区域标签（需求 §3.7 硬约束②）。
   *
   * 号源唯一性的三要素是「服务商 + 渠道 + 区域标签」，缺了区域就无法
   * 表达"同一服务商在同一渠道的不同区域各有一个号源"——这是合规要求：
   * 不同区域的收单主体与税务归属可能不同，混用一个号源会把两地的
   * 交易记到同一个结算主体上。
   */
  readonly channel_code: string
  readonly channel_name: string
  readonly sp_no: string
  readonly owner_tenant_id: string
  readonly access_mode: string
  readonly status: string
  readonly remain_quota_fen: number
  readonly remain_quota_display: string
  readonly single_limit_fen: number
  readonly single_limit_display: string
  readonly daily_limit_fen: number
  readonly daily_limit_display: string
  readonly success_rate_bp: number
  readonly unknown_count: number
  readonly abnormal_pending: number
  readonly cert_expire_date: string
  readonly cost_version: string
  readonly cost_bp: number
  readonly reserve_ratio_bp: number
  readonly allocated_fen: number
}

export const SOURCES: readonly FixtureSource[] = [
  {
    source_no: 'A-001',
    region_tag: '华东',
    source_name: 'A 公司餐饮主号源',
    channel_code: 'WXPAY',
    channel_name: '微信支付',
    sp_no: 'SP20260001',
    owner_tenant_id: TENANTS.spA,
    access_mode: '直签',
    status: 'EFFECTIVE',
    remain_quota_fen: 32000000,
    remain_quota_display: formatFen(32000000),
    single_limit_fen: 500000,
    single_limit_display: formatFen(500000),
    daily_limit_fen: 50000000,
    daily_limit_display: formatFen(50000000),
    success_rate_bp: 9962,
    unknown_count: 2,
    abnormal_pending: 1,
    cert_expire_date: '2027-02-11',
    cost_version: 'CV-2026-11-01',
    cost_bp: 20,
    reserve_ratio_bp: 1000,
    allocated_fen: 32000000
  },
  {
    source_no: 'A-002',
    region_tag: '华南',
    source_name: 'A 公司零售号源',
    channel_code: 'WXPAY',
    channel_name: '微信支付',
    sp_no: 'SP20260001',
    owner_tenant_id: TENANTS.spA,
    access_mode: '直签',
    status: 'WARNING',
    remain_quota_fen: 4200000,
    remain_quota_display: formatFen(4200000),
    single_limit_fen: 200000,
    single_limit_display: formatFen(200000),
    daily_limit_fen: 20000000,
    daily_limit_display: formatFen(20000000),
    success_rate_bp: 9873,
    unknown_count: 11,
    abnormal_pending: 4,
    cert_expire_date: '2026-12-22',
    cost_version: 'CV-2026-11-15',
    cost_bp: 22,
    reserve_ratio_bp: 1000,
    allocated_fen: 12000000
  },
  {
    source_no: 'A-Z001',
    region_tag: '华北',
    source_name: 'A 公司支付宝号源',
    channel_code: 'ALIPAY',
    channel_name: '支付宝',
    sp_no: 'SP20260001',
    owner_tenant_id: TENANTS.spA,
    access_mode: '直签',
    status: 'EFFECTIVE',
    remain_quota_fen: 18000000,
    remain_quota_display: formatFen(18000000),
    single_limit_fen: 500000,
    single_limit_display: formatFen(500000),
    daily_limit_fen: 30000000,
    daily_limit_display: formatFen(30000000),
    success_rate_bp: 9978,
    unknown_count: 0,
    abnormal_pending: 0,
    cert_expire_date: '2027-05-09',
    cost_version: 'CV-2026-10-20',
    cost_bp: 18,
    reserve_ratio_bp: 1000,
    allocated_fen: 9000000
  },
  {
    source_no: 'B-001',
    region_tag: '华东',
    source_name: 'B 公司生活号源',
    channel_code: 'WXPAY',
    channel_name: '微信支付',
    sp_no: 'SP20260002',
    owner_tenant_id: TENANTS.spB,
    access_mode: '上游转接',
    status: 'NOT_EFFECTIVE',
    remain_quota_fen: 0,
    remain_quota_display: formatFen(0),
    single_limit_fen: 100000,
    single_limit_display: formatFen(100000),
    daily_limit_fen: 5000000,
    daily_limit_display: formatFen(5000000),
    success_rate_bp: 0,
    unknown_count: 0,
    abnormal_pending: 0,
    cert_expire_date: '2027-04-01',
    cost_version: 'CV-2026-12-01',
    cost_bp: 25,
    reserve_ratio_bp: 1000,
    allocated_fen: 0
  },
  {
    source_no: 'C-001',
    region_tag: '华南',
    source_name: 'C 公司美业号源',
    channel_code: 'WXPAY',
    channel_name: '微信支付',
    sp_no: 'SP20260003',
    owner_tenant_id: TENANTS.spC,
    access_mode: '直签',
    status: 'SUSPENDED',
    remain_quota_fen: 0,
    remain_quota_display: formatFen(0),
    single_limit_fen: 300000,
    single_limit_display: formatFen(300000),
    daily_limit_fen: 10000000,
    daily_limit_display: formatFen(10000000),
    success_rate_bp: 9410,
    unknown_count: 37,
    abnormal_pending: 9,
    cert_expire_date: '2026-12-14',
    cost_version: 'CV-2026-09-05',
    cost_bp: 24,
    reserve_ratio_bp: 1000,
    allocated_fen: 8000000
  },
  {
    source_no: 'E-001',
    region_tag: '华北',
    source_name: 'E 公司银联综合号源',
    channel_code: 'UNIONPAY',
    channel_name: '银联·银行',
    sp_no: 'SP20260002',
    owner_tenant_id: TENANTS.spB,
    access_mode: '上游转接',
    status: 'OFFLINE',
    remain_quota_fen: 0,
    remain_quota_display: formatFen(0),
    single_limit_fen: 1000000,
    single_limit_display: formatFen(1000000),
    daily_limit_fen: 60000000,
    daily_limit_display: formatFen(60000000),
    success_rate_bp: 9700,
    unknown_count: 3,
    abnormal_pending: 2,
    cert_expire_date: '2026-12-26',
    cost_version: 'CV-2026-08-11',
    cost_bp: 28,
    reserve_ratio_bp: 2000,
    allocated_fen: 40000000
  },
  {
    source_no: 'F-001',
    region_tag: '华东',
    source_name: 'F 公司物业缴费号源',
    channel_code: 'UNIONPAY',
    channel_name: '银联·银行',
    sp_no: 'SP20260003',
    owner_tenant_id: TENANTS.spC,
    access_mode: '上游转接',
    status: 'EFFECTIVE',
    remain_quota_fen: 26000000,
    remain_quota_display: formatFen(26000000),
    single_limit_fen: 2000000,
    single_limit_display: formatFen(2000000),
    daily_limit_fen: 80000000,
    daily_limit_display: formatFen(80000000),
    success_rate_bp: 9902,
    unknown_count: 1,
    abnormal_pending: 0,
    cert_expire_date: '2027-07-19',
    cost_version: 'CV-2026-11-28',
    cost_bp: 26,
    reserve_ratio_bp: 1500,
    allocated_fen: 50000000
  }
]

// ---------------------------------------------------------------- 直连商户

export interface FixtureDirect {
  readonly tenant_id: string
  readonly mch_no: string
  readonly mch_name: string
  readonly status: string
  readonly settle_mode: string
  readonly channel_code: string
  readonly combine_pay_enabled: number
  readonly credit_code: string
  readonly sign_status: string
  readonly sign_protocol_version: string
  readonly own_merchant_no: string | null
  readonly store_count: number
  readonly created_at: string
}

export const DIRECT_MERCHANTS: readonly FixtureDirect[] = [
  {
    tenant_id: TENANTS.dmChain,
    mch_no: 'D202600001',
    mch_name: '某连锁品牌总部',
    status: 'ACTIVE',
    settle_mode: 'T1',
    channel_code: 'WXPAY',
    combine_pay_enabled: 1,
    credit_code: '91110108MA01CD9E1F',
    sign_status: 'SIGNED',
    sign_protocol_version: 'v2026-07',
    own_merchant_no: 'wx_direct_888',
    store_count: 2,
    created_at: daysAgo(300)
  },
  {
    tenant_id: TENANTS.dmBank,
    mch_no: 'D202600002',
    mch_name: '某大型企业客户',
    status: 'PENDING_SIGN',
    settle_mode: 'D1',
    channel_code: 'UNIONPAY',
    combine_pay_enabled: 0,
    credit_code: '91310101MA1GH2J3K4',
    sign_status: 'NOT_SIGNED',
    sign_protocol_version: '',
    own_merchant_no: null,
    store_count: 1,
    created_at: daysAgo(8)
  }
]

// ---------------------------------------------------------------- 交易

export interface FixtureOrder {
  readonly pay_no: string
  readonly out_trade_no: string
  readonly tenant_id: string
  readonly mch_no: string
  readonly mch_name: string
  readonly app_id: string
  readonly scene: string
  readonly amount: number
  readonly amount_display: string
  readonly fee: number
  readonly paid_amount: number | null
  readonly channel_code: string
  readonly source_no: string
  readonly status: string
  readonly channel_status: string
  readonly expire_at: string | null
  readonly paid_at: string | null
  readonly created_at: string
}

const ORDER_SEED: readonly (readonly [string, string, number, string, string, string, number])[] = [
  ['P20261208170001', 'M202600001', 12800, 'SUCCESS', 'WXPAY', 'A-001', 6],
  ['P20261208170002', 'M202600001', 45800, 'SUCCESS', 'WXPAY', 'A-001', 14],
  ['P20261208170003', 'M202600002', 2300, 'PROCESSING', 'WXPAY', 'A-002', 21],
  ['P20261208170004', 'M202600003', 9990, 'SUCCESS', 'ALIPAY', 'A-Z001', 33],
  ['P20261208170005', 'M202600004', 1200000, 'FAILED', 'UNIONPAY', 'F-001', 48],
  ['P20261208170006', 'M202600002', 6800, 'UNKNOWN', 'WXPAY', 'A-002', 62],
  ['P20261208170007', 'M202600001', 8800, 'CLOSED', 'WXPAY', 'A-001', 95],
  ['P20261208170008', 'M202600003', 15600, 'SUCCESS', 'ALIPAY', 'A-Z001', 120],
  ['P20261208170009', 'M202600004', 320000, 'REFUNDED', 'UNIONPAY', 'F-001', 180],
  ['P20261208170010', 'M202600001', 5200, 'SUCCESS', 'WXPAY', 'A-001', 240],
  ['P20261208170011', 'M202600002', 12000, 'SUCCESS', 'WXPAY', 'A-002', 300],
  ['P20261208170012', 'M202600003', 7300, 'PROCESSING', 'ALIPAY', 'A-Z001', 400]
]

export const ORDERS: readonly FixtureOrder[] = ORDER_SEED.map(
  ([payNo, mchNo, amount, status, channel, sourceNo, minutes]) => {
    const mch = MERCHANTS.find((item) => item.mch_no === mchNo)
    return {
      pay_no: payNo,
      out_trade_no: `OUT-${payNo.slice(-8)}`,
      tenant_id: mch?.tenant_id ?? TENANTS.mchHotpot,
      mch_no: mchNo,
      mch_name: mch?.mch_name ?? '未知商户',
      app_id: `app_${mchNo.toLowerCase()}`,
      scene: channel === 'ALIPAY' ? 'ALIPAY_QR' : channel === 'UNIONPAY' ? 'UNION_QR' : 'WXPAY_QR',
      amount,
      amount_display: formatFen(amount),
      fee: Math.round((amount * 38) / 10000),
      paid_amount: status === 'SUCCESS' || status === 'REFUNDED' ? amount : null,
      channel_code: channel,
      source_no: sourceNo,
      status,
      channel_status: status === 'SUCCESS' ? 'SUCCESS' : status,
      expire_at: minutesAgo(minutes - 30),
      paid_at: status === 'SUCCESS' || status === 'REFUNDED' ? minutesAgo(minutes - 1) : null,
      created_at: minutesAgo(minutes)
    }
  }
)

// ---------------------------------------------------------------- 结算

export interface FixtureSettle {
  readonly settle_no: string
  readonly tenant_id: string
  readonly tenant_name: string
  readonly period: string
  readonly cycle: string
  readonly gross: number
  readonly gross_display: string
  readonly fee: number
  readonly refund_amt: number
  readonly adjust_amt: number
  readonly net: number
  readonly net_display: string
  readonly split_amount: number
  readonly penalty_and_arrears: number
  readonly status: string
  readonly created_at: string
  readonly calc_at: string | null
  readonly confirmed_by: string | null
  readonly paid_at: string | null
}

export const SETTLEMENTS: readonly FixtureSettle[] = [
  {
    settle_no: 'ST20261207001',
    tenant_id: TENANTS.mchHotpot,
    tenant_name: '张三火锅店',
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
    status: 'CONFIRMED',
    created_at: daysAgo(2),
    calc_at: daysAgo(2),
    confirmed_by: 'finance.li',
    paid_at: daysAgo(1)
  },
  {
    settle_no: 'ST20261207002',
    tenant_id: TENANTS.mchMilkTea,
    tenant_name: '李四奶茶店',
    period: '2026-12-06',
    cycle: 'T1',
    gross: 324500,
    gross_display: formatFen(324500),
    fee: 1363,
    refund_amt: 0,
    adjust_amt: -5000,
    net: 318137,
    net_display: formatFen(318137),
    split_amount: 0,
    penalty_and_arrears: 0,
    status: 'CALCULATED',
    created_at: daysAgo(1),
    calc_at: daysAgo(1),
    confirmed_by: null,
    paid_at: null
  },
  {
    settle_no: 'ST20261207003',
    tenant_id: TENANTS.mchStore,
    tenant_name: '王五便利店',
    period: '2026-12-06',
    cycle: 'D1',
    gross: 987600,
    gross_display: formatFen(987600),
    fee: 3457,
    refund_amt: 0,
    adjust_amt: 0,
    net: 984143,
    net_display: formatFen(984143),
    split_amount: 12000,
    penalty_and_arrears: 0,
    status: 'BLOCKED',
    created_at: daysAgo(1),
    calc_at: daysAgo(1),
    confirmed_by: null,
    paid_at: null
  }
]

// ---------------------------------------------------------------- 对账差异

export interface FixtureReconDiff {
  readonly diff_no: string
  readonly batch_no: string
  readonly pay_no: string | null
  readonly tenant_id: string
  readonly diff_type: string
  readonly platform_amount_fen: number
  readonly channel_amount_fen: number
  readonly diff_amount_fen: number
  readonly diff_amount_display: string
  readonly status: string
  readonly first_seen_at: string
  readonly deadline_at: string
  readonly handler: string | null
  readonly action: string | null
}

export const RECON_DIFFS: readonly FixtureReconDiff[] = [
  {
    diff_no: 'DF20261208001',
    batch_no: 'RC20261207001',
    pay_no: 'P20261208170001',
    tenant_id: TENANTS.mchHotpot,
    diff_type: 'AMOUNT_MISMATCH',
    platform_amount_fen: 12800,
    channel_amount_fen: 12600,
    diff_amount_fen: 200,
    diff_amount_display: formatFen(200),
    status: 'PENDING',
    first_seen_at: daysAgo(1),
    deadline_at: minutesAgo(-720),
    handler: null,
    action: null
  },
  {
    diff_no: 'DF20261208002',
    batch_no: 'RC20261207001',
    pay_no: null,
    tenant_id: TENANTS.mchStore,
    diff_type: 'CHANNEL_ONLY',
    platform_amount_fen: 0,
    channel_amount_fen: 45800,
    diff_amount_fen: 45800,
    diff_amount_display: formatFen(45800),
    status: 'PENDING',
    first_seen_at: minutesAgo(600),
    deadline_at: minutesAgo(-780),
    handler: null,
    action: null
  },
  {
    diff_no: 'DF20261208003',
    batch_no: 'RC20261206001',
    pay_no: 'P20261208170009',
    tenant_id: TENANTS.mchEstate,
    diff_type: 'FEE_MISMATCH',
    platform_amount_fen: 320000,
    channel_amount_fen: 320000,
    diff_amount_fen: 640,
    diff_amount_display: formatFen(640),
    status: 'RESOLVED',
    first_seen_at: daysAgo(2),
    deadline_at: daysAgo(1),
    handler: 'finance.li',
    action: 'SUPPLEMENT'
  }
]

// ---------------------------------------------------------------- 风控

export interface FixtureRiskRule {
  readonly rule_no: string
  readonly rule_name: string
  readonly status: string
  readonly risk_level: string
  readonly scene: string
  readonly threshold: string
  readonly action: string
  readonly version_no: number
  readonly hit_count: number
}

export const RISK_RULES: readonly FixtureRiskRule[] = [
  {
    rule_no: 'RR-001',
    rule_name: '单笔大额拦截',
    status: 'ENABLED',
    risk_level: 'HIGH',
    scene: '支付',
    threshold: '单笔 ≥ ¥50,000',
    action: '人工复核',
    version_no: 4,
    hit_count: 12
  },
  {
    rule_no: 'RR-002',
    rule_name: '异地高频',
    status: 'ENABLED',
    risk_level: 'MEDIUM',
    scene: '支付',
    threshold: '10 分钟内跨省 ≥ 3 笔',
    action: '加验证',
    version_no: 2,
    hit_count: 87
  },
  {
    rule_no: 'RR-003',
    rule_name: '夜间集中退款',
    status: 'DISABLED',
    risk_level: 'MEDIUM',
    scene: '退款',
    threshold: '02:00–05:00 退款 ≥ 5 笔',
    action: '告警',
    version_no: 1,
    hit_count: 0
  }
]

// ---------------------------------------------------------------- 账号与角色

export interface FixtureAccount {
  readonly userNo: string
  readonly tenantId: string
  readonly ownerType: string
  readonly loginName: string
  readonly displayName: string
  readonly status: string
  readonly roles: readonly string[]
  readonly mobileMask: string
  readonly lastLoginAt: string | null
  readonly createdAt: string
  readonly pwdMustChange: boolean
}

export const ACCOUNTS: readonly FixtureAccount[] = [
  {
    userNo: 'U0001',
    tenantId: TENANTS.platform,
    ownerType: 'PLATFORM',
    loginName: 'admin',
    displayName: '平台管理员',
    status: 'ACTIVE',
    roles: ['ADMIN'],
    mobileMask: '138****0001',
    lastLoginAt: minutesAgo(20),
    createdAt: daysAgo(500),
    pwdMustChange: false
  },
  {
    userNo: 'U0002',
    tenantId: TENANTS.platform,
    ownerType: 'PLATFORM',
    loginName: 'finance.li',
    displayName: '李财务',
    status: 'ACTIVE',
    roles: ['FINANCE'],
    mobileMask: '139****0002',
    lastLoginAt: minutesAgo(180),
    createdAt: daysAgo(300),
    pwdMustChange: false
  },
  {
    userNo: 'U0003',
    tenantId: TENANTS.platform,
    ownerType: 'PLATFORM',
    loginName: 'ops.wang',
    displayName: '王运营',
    status: 'DISABLED',
    roles: ['OPS'],
    mobileMask: '137****0003',
    lastLoginAt: daysAgo(40),
    createdAt: daysAgo(200),
    pwdMustChange: false
  },
  {
    userNo: 'U0101',
    tenantId: TENANTS.spA,
    ownerType: 'SP',
    loginName: 'sp.a.admin',
    displayName: 'A 公司管理员',
    status: 'ACTIVE',
    roles: ['SP_ADMIN'],
    mobileMask: '136****0101',
    lastLoginAt: minutesAgo(45),
    createdAt: daysAgo(400),
    pwdMustChange: false
  }
]

export interface FixtureRole {
  readonly roleCode: string
  readonly roleName: string
  readonly tenantId: string
  readonly builtin: boolean
  readonly status: string
  readonly permissionCount: number
  readonly accountCount: number
  readonly remark: string
}

export const ROLES: readonly FixtureRole[] = [
  {
    roleCode: 'ADMIN',
    roleName: '平台管理员',
    tenantId: TENANTS.platform,
    builtin: true,
    status: 'ACTIVE',
    permissionCount: 263,
    accountCount: 1,
    remark: '全平台权限，内置不可编辑'
  },
  {
    roleCode: 'FINANCE',
    roleName: '平台财务',
    tenantId: TENANTS.platform,
    builtin: true,
    status: 'ACTIVE',
    permissionCount: 96,
    accountCount: 1,
    remark: '结算、对账、发票、调账'
  },
  {
    roleCode: 'OPS',
    roleName: '平台运营',
    tenantId: TENANTS.platform,
    builtin: true,
    status: 'ACTIVE',
    permissionCount: 142,
    accountCount: 1,
    remark: '渠道、商户、路由、风控'
  },
  {
    roleCode: 'SP_ADMIN',
    roleName: '服务商管理员',
    tenantId: TENANTS.spA,
    builtin: true,
    status: 'ACTIVE',
    permissionCount: 58,
    accountCount: 1,
    remark: '本服务商全量，不含平台专属码'
  }
]

// ---------------------------------------------------------------- 日志

export interface FixtureLog {
  readonly log_no: string
  readonly log_type: string
  readonly action: string
  readonly actor: string
  readonly tenant_id: string
  readonly target: string
  readonly result: string
  readonly request_id: string
  readonly trace_id: string
  readonly created_at: string
  readonly detail_json: string
  readonly prev_hash: string
  readonly curr_hash: string
}

const LOG_TYPES = [
  'OP',
  'LOGIN',
  'API',
  'ACCESS',
  'ROUTE_DECISION',
  'ACT_AS',
  'VIEW_AS',
  'EXPORT'
] as const

export const LOGS: readonly FixtureLog[] = Array.from({ length: 48 }, (_v, index) => {
  const type = LOG_TYPES[index % LOG_TYPES.length] ?? 'OP'
  const minute = index * 13
  return {
    log_no: `LG20261208${String(index + 1).padStart(4, '0')}`,
    log_type: type,
    action:
      type === 'LOGIN'
        ? 'PASSWORD_LOGIN'
        : type === 'EXPORT'
          ? 'EXPORT_TRADE'
          : type === 'ROUTE_DECISION'
            ? 'ROUTE_DECIDE'
            : type === 'VIEW_AS'
              ? 'ENTER_VIEW_AS'
              : type === 'ACT_AS'
                ? 'ENTER_ACT_AS'
                : type === 'API'
                  ? 'OPEN_API_CALL'
                  : type === 'ACCESS'
                    ? 'PERMISSION_DENY'
                    : 'UPDATE_CHANNEL',
    actor: index % 3 === 0 ? 'admin' : index % 3 === 1 ? 'finance.li' : 'sp.a.admin',
    tenant_id: index % 3 === 2 ? TENANTS.spA : TENANTS.platform,
    target:
      type === 'LOGIN'
        ? 'entry=MGMT'
        : type === 'EXPORT'
          ? 'trade.order'
          : type === 'ROUTE_DECISION'
            ? 'source=A-001'
            : 'channel=WXPAY',
    result: type === 'ACCESS' ? 'DENY' : 'SUCCESS',
    request_id: `req_fixture_log_${index + 1}`,
    trace_id: `tr_fixture_log_${index + 1}`,
    created_at: minutesAgo(minute),
    detail_json: JSON.stringify({ note: 'fixtures 演示记录', seq: index + 1 }),
    prev_hash: `h${String(index).padStart(6, '0')}`,
    curr_hash: `h${String(index + 1).padStart(6, '0')}`
  }
})

// ---------------------------------------------------------------- 定时任务

export interface FixtureJob {
  readonly job_code: string
  readonly job_name: string
  readonly job_group: string
  readonly cron: string
  readonly shard_total: number
  readonly status: string
  readonly readonly_flags: readonly string[]
  readonly fund_related: boolean
  readonly last_run_at: string | null
  readonly last_run_status: string | null
  readonly last_elapsed_ms: number | null
  readonly next_run_at: string | null
}

export const JOBS: readonly FixtureJob[] = [
  {
    job_code: 'T-01',
    job_name: '结算单生成',
    job_group: 'FUND',
    cron: '0 10 1 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: ['NO_DISABLE'],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-02',
    job_name: '结算复核提醒',
    job_group: 'FUND',
    cron: '0 20 1 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-03',
    job_name: '分账执行/重试',
    job_group: 'FUND',
    cron: '0 30 1 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-04',
    job_name: '结算结果核对',
    job_group: 'FUND',
    cron: '0 40 1 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-05',
    job_name: '划付执行提醒',
    job_group: 'FUND',
    cron: '0 50 1 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-06',
    job_name: '分润发放',
    job_group: 'FUND',
    cron: '0 0 2 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-07',
    job_name: '账户资金巡检',
    job_group: 'FUND',
    cron: '0 10 2 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-08',
    job_name: '尾差归集',
    job_group: 'FUND',
    cron: '0 20 2 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-09',
    job_name: '尾差台账汇总',
    job_group: 'FUND',
    cron: '0 30 2 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-10',
    job_name: '保证金流水核对',
    job_group: 'FUND',
    cron: '0 40 2 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-11',
    job_name: '对账单文件拉取',
    job_group: 'RECON',
    cron: '0 30 2 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-12',
    job_name: '对账单解析',
    job_group: 'RECON',
    cron: '0 0 3 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-13',
    job_name: '逐笔比对',
    job_group: 'RECON',
    cron: '0 30 3 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-14',
    job_name: '差异入池',
    job_group: 'RECON',
    cron: '0 0 4 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-15',
    job_name: '差异归属检查',
    job_group: 'RECON',
    cron: '0 30 4 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-16',
    job_name: '对账批次归档',
    job_group: 'RECON',
    cron: '0 0 5 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-17',
    job_name: '对账结果汇总上报',
    job_group: 'RECON',
    cron: '0 30 5 * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-18',
    job_name: '未知态查单',
    job_group: 'TRADE',
    cron: '0 */5 * * * ?',
    shard_total: 2,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-19',
    job_name: '超时关单',
    job_group: 'TRADE',
    cron: '0 */5 * * * ?',
    shard_total: 2,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-20',
    job_name: '异常单推进',
    job_group: 'TRADE',
    cron: '0 */5 * * * ?',
    shard_total: 2,
    status: 'ENABLED',
    readonly_flags: ['NO_DISABLE'],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-21',
    job_name: '异常池 24h 终态收敛',
    job_group: 'TRADE',
    cron: '0 */10 * * * ?',
    shard_total: 2,
    status: 'ENABLED',
    readonly_flags: ['SHARD_LOCKED', 'NO_DISABLE'],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-22',
    job_name: '支付结果补偿',
    job_group: 'TRADE',
    cron: '0 */5 * * * ?',
    shard_total: 2,
    status: 'ENABLED',
    readonly_flags: ['NO_DISABLE'],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-23',
    job_name: '挂单/关单巡检',
    job_group: 'TRADE',
    cron: '0 */5 * * * ?',
    shard_total: 2,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-24',
    job_name: '回调重投',
    job_group: 'NOTIFY',
    cron: '0 */1 * * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: false,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-25',
    job_name: '商户通知补投',
    job_group: 'NOTIFY',
    cron: '0 */1 * * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: false,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-26',
    job_name: '短信发送',
    job_group: 'NOTIFY',
    cron: '0 */1 * * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: false,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-27',
    job_name: '消息推送',
    job_group: 'NOTIFY',
    cron: '0 */1 * * * ?',
    shard_total: 4,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: false,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-28',
    job_name: '指标巡检',
    job_group: 'ALERT',
    cron: '0 */5 * * * ?',
    shard_total: 1,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: false,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-29',
    job_name: '阈值判定',
    job_group: 'ALERT',
    cron: '0 */5 * * * ?',
    shard_total: 1,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: false,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-30',
    job_name: '告警升级',
    job_group: 'ALERT',
    cron: '0 */5 * * * ?',
    shard_total: 1,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: false,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-31',
    job_name: '号源健康刷新',
    job_group: 'ALERT',
    cron: '0 */5 * * * ?',
    shard_total: 1,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: false,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-32',
    job_name: '证书到期预警',
    job_group: 'ALERT',
    cron: '0 0 9 * * ?',
    shard_total: 1,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: false,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-33',
    job_name: '租户欠费巡检/降档',
    job_group: 'ALERT',
    cron: '0 0 8 * * ?',
    shard_total: 1,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: false,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-34',
    job_name: '风险巡检计划提醒',
    job_group: 'ALERT',
    cron: '0 0 3 * * ?',
    shard_total: 1,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: false,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-35',
    job_name: '日切',
    job_group: 'MAINT',
    cron: '0 0 0 * * ?',
    shard_total: 1,
    status: 'ENABLED',
    readonly_flags: ['NO_RERUN'],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-36',
    job_name: '归档',
    job_group: 'MAINT',
    cron: '0 30 4 * * ?',
    shard_total: 1,
    status: 'ENABLED',
    readonly_flags: ['NO_RERUN'],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-37',
    job_name: '补归档',
    job_group: 'MAINT',
    cron: '0 0 5 * * ?',
    shard_total: 1,
    status: 'ENABLED',
    readonly_flags: ['NO_RERUN'],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-38',
    job_name: '数据清理',
    job_group: 'MAINT',
    cron: '0 0 4 * * ?',
    shard_total: 1,
    status: 'ENABLED',
    readonly_flags: [],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-LIFECYCLE',
    job_name: '租户生命周期推进',
    job_group: 'MAINT',
    cron: '0 0 2 * * ?',
    shard_total: 1,
    status: 'ENABLED',
    readonly_flags: ['NO_DISABLE', 'NO_RERUN'],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  },
  {
    job_code: 'T-REFUND-QUERY',
    job_name: '退款未知态查单',
    job_group: 'TRADE',
    cron: '0 */5 * * * ?',
    shard_total: 2,
    status: 'ENABLED',
    readonly_flags: ['NO_DISABLE'],
    fund_related: true,
    last_run_at: null,
    last_run_status: null,
    last_elapsed_ms: null,
    next_run_at: null
  }
]

// ---------------------------------------------------------------- 审批

export interface FixtureApproval {
  readonly approval_no: string
  readonly biz_type: string
  readonly title: string
  readonly applicant: string
  readonly status: string
  readonly submitted_at: string
  readonly sla_deadline: string
  readonly executed: boolean
  readonly summary: string
}

export const APPROVALS: readonly FixtureApproval[] = [
  {
    approval_no: 'APV20261208001',
    biz_type: 'RATE_CHANGE',
    title: '张三火锅店 费率 0.38% → 0.36%',
    applicant: 'sp.a.admin',
    status: 'APPROVED_PENDING_EXEC',
    submitted_at: minutesAgo(120),
    sla_deadline: minutesAgo(-120),
    executed: false,
    summary: '恒等式成立：成本 0.20% + 分润 0.15% + 留存 0.01%；待生效 2026-12-09 00:00'
  },
  {
    approval_no: 'APV20261208002',
    biz_type: 'CHANNEL_OFFLINE',
    title: '银联·银行 渠道下线',
    applicant: 'ops.wang',
    status: 'PENDING',
    submitted_at: minutesAgo(40),
    sla_deadline: minutesAgo(-200),
    executed: false,
    summary: '在途 0 笔，2 个号源需同步停用'
  },
  {
    approval_no: 'APV20261207003',
    biz_type: 'ADJUST',
    title: '李四奶茶店 调账 +¥50.00',
    applicant: 'finance.li',
    status: 'APPROVED',
    submitted_at: daysAgo(1),
    sla_deadline: daysAgo(1),
    executed: true,
    summary: '双人复核已完成，凭证 ADJ-20261207-01 已入账'
  }
]
