import { formatFen } from '@pos-web/shared'
import type {
  AgentProfitItem,
  BatchRateResult,
  MerchantRateView,
  RateSubmitResult,
  RateTrialResult,
  RateVersion,
  SpProfitView
} from '../rate'
import { checkAgentChain, formatBp, type AgentProfitRule } from '../rate-rules'
import { MERCHANTS, SERVICE_PROVIDERS, SOURCES, daysAgo, minutesAgo } from './seed'

/**
 * 费率与分润 fixtures（需求 §5.7）。
 *
 * 纪律：**校验逻辑复用 `rate-rules.ts`，不在这里重写一次**。
 * 界面校验与接口校验必须是同一个函数，否则会出现"界面绿、接口红"这种最伤信任的错。
 */

const BASIS_BY_TARGET: Readonly<Record<string, string>> = {
  MERCHANT: 'FC-2026-1201',
  CHANNEL_COST: 'CT-2026-11-15',
  SP_PROFIT: 'HT-2026-0301'
}

// ------------------------------------------------------------- 商户费率

interface MerchantRateSeed {
  readonly mch_no: string
  readonly rate_bp: number
  readonly cost_bp: number
  readonly sp_profit_bp: number
  readonly version_no: string
  readonly effective_from: string
  readonly self_min_bp: number
  readonly self_max_bp: number
  readonly dimension: string
  readonly dimension_value: string
  readonly has_pending: boolean
  readonly status: RateVersion['status']
}

const MERCHANT_RATE_SEEDS: readonly MerchantRateSeed[] = [
  {
    mch_no: 'M202600001',
    rate_bp: 38,
    cost_bp: 20,
    sp_profit_bp: 15,
    version_no: 'RV-2026-1201-01',
    effective_from: daysAgo(7),
    self_min_bp: 25,
    self_max_bp: 60,
    dimension: '商户',
    dimension_value: '全部类目',
    has_pending: true,
    status: 'EFFECTIVE'
  },
  {
    mch_no: 'M202600002',
    rate_bp: 42,
    cost_bp: 22,
    sp_profit_bp: 17,
    version_no: 'RV-2026-1128-02',
    effective_from: daysAgo(10),
    self_min_bp: 28,
    self_max_bp: 65,
    dimension: '类目',
    dimension_value: '5814 奶茶饮品',
    has_pending: false,
    status: 'EFFECTIVE'
  },
  {
    mch_no: 'M202600003',
    rate_bp: 35,
    cost_bp: 18,
    sp_profit_bp: 14,
    version_no: 'RV-2026-1120-03',
    effective_from: daysAgo(18),
    self_min_bp: 24,
    self_max_bp: 55,
    dimension: '商户',
    dimension_value: '全部类目',
    has_pending: false,
    status: 'EFFECTIVE'
  },
  {
    mch_no: 'M202600004',
    rate_bp: 60,
    cost_bp: 26,
    sp_profit_bp: 28,
    version_no: 'RV-2026-1015-04',
    effective_from: daysAgo(54),
    self_min_bp: 30,
    self_max_bp: 80,
    dimension: '商户',
    dimension_value: '全部类目',
    has_pending: true,
    status: 'PENDING_EFFECT'
  }
]

export const MERCHANT_RATES: readonly MerchantRateView[] = MERCHANT_RATE_SEEDS.map((seed) => {
  const mch = MERCHANTS.find((row) => row.mch_no === seed.mch_no)
  const sp = SERVICE_PROVIDERS.find((row) => row.sp_no === mch?.sp_no)
  const source = SOURCES.find((row) => row.source_no === mch?.source_no)
  return {
    mch_no: seed.mch_no,
    mch_name: mch?.mch_name ?? seed.mch_no,
    sp_no: mch?.sp_no ?? '',
    sp_name: sp?.sp_name ?? '',
    channel_code: mch?.channel_code ?? '',
    source_no: mch?.source_no ?? '',
    rate_bp: seed.rate_bp,
    rate_display: formatBp(seed.rate_bp),
    cost_bp: seed.cost_bp,
    sp_profit_bp: seed.sp_profit_bp,
    // 平台留存不单独配置，由恒等式推导（§1.2）。这里按推导值给出，保证种子自洽。
    platform_keep_bp: seed.rate_bp - seed.cost_bp - seed.sp_profit_bp,
    version_no: seed.version_no,
    effective_from: seed.effective_from,
    self_min_bp: seed.self_min_bp,
    self_max_bp: seed.self_max_bp,
    min_cost_bp: source?.cost_bp ?? seed.cost_bp,
    has_pending: seed.has_pending
  }
})

// ------------------------------------------------------------- 版本台账

export const RATE_VERSIONS: readonly RateVersion[] = [
  {
    version_no: 'RV-2026-1208-05',
    target_type: 'MERCHANT',
    target_no: 'M202600001',
    target_name: '张三火锅店',
    dimension: '商户',
    dimension_value: '全部类目',
    rate_bp: 36,
    rate_display: formatBp(36),
    status: 'APPROVING',
    basis_no: 'FC-2026-1208',
    effective_from: daysAgo(-1),
    effective_to: null,
    submitted_by: 'sp.a.admin',
    approved_by: null,
    executed_by: null,
    created_at: minutesAgo(120),
    has_pending: true
  },
  {
    version_no: 'RV-2026-1208-06',
    target_type: 'MERCHANT',
    target_no: 'M202600004',
    target_name: '某物业公司',
    dimension: '商户',
    dimension_value: '全部类目',
    rate_bp: 58,
    rate_display: formatBp(58),
    status: 'PENDING_EFFECT',
    basis_no: 'FC-2026-1202',
    effective_from: daysAgo(-2),
    effective_to: null,
    submitted_by: 'ops.wang',
    approved_by: 'admin',
    executed_by: null,
    created_at: daysAgo(2),
    has_pending: true
  },
  {
    version_no: 'RV-2026-1201-01',
    target_type: 'MERCHANT',
    target_no: 'M202600001',
    target_name: '张三火锅店',
    dimension: '商户',
    dimension_value: '全部类目',
    rate_bp: 38,
    rate_display: formatBp(38),
    status: 'EFFECTIVE',
    basis_no: 'FC-2026-1201',
    effective_from: daysAgo(7),
    effective_to: null,
    submitted_by: 'sp.a.admin',
    approved_by: 'admin',
    executed_by: 'admin',
    created_at: daysAgo(8),
    has_pending: false
  },
  {
    version_no: 'RV-2026-1128-02',
    target_type: 'MERCHANT',
    target_no: 'M202600002',
    target_name: '李四奶茶店',
    dimension: '类目',
    dimension_value: '5814 奶茶饮品',
    rate_bp: 42,
    rate_display: formatBp(42),
    status: 'EFFECTIVE',
    basis_no: 'FC-2026-1128',
    effective_from: daysAgo(10),
    effective_to: null,
    submitted_by: 'sp.a.admin',
    approved_by: 'admin',
    executed_by: 'admin',
    created_at: daysAgo(11),
    has_pending: false
  },
  {
    version_no: 'RV-2026-1120-03',
    target_type: 'MERCHANT',
    target_no: 'M202600003',
    target_name: '王五便利店',
    dimension: '商户',
    dimension_value: '全部类目',
    rate_bp: 35,
    rate_display: formatBp(35),
    status: 'EFFECTIVE',
    basis_no: 'FC-2026-1120',
    effective_from: daysAgo(18),
    effective_to: null,
    submitted_by: 'sp.a.admin',
    approved_by: 'admin',
    executed_by: 'admin',
    created_at: daysAgo(19),
    has_pending: false
  },
  {
    version_no: 'CV-2026-11-15',
    target_type: 'CHANNEL_COST',
    target_no: 'A-001',
    target_name: 'A 公司餐饮主号源',
    dimension: '号源',
    dimension_value: 'A-001',
    rate_bp: 20,
    rate_display: formatBp(20),
    status: 'EFFECTIVE',
    basis_no: 'CT-2026-11-15',
    effective_from: daysAgo(23),
    effective_to: null,
    submitted_by: 'ops.wang',
    approved_by: 'admin',
    executed_by: 'admin',
    created_at: daysAgo(24),
    has_pending: false
  },
  {
    version_no: 'CV-2026-09-05',
    target_type: 'CHANNEL_COST',
    target_no: 'C-001',
    target_name: 'C 公司美业号源',
    dimension: '号源',
    dimension_value: 'C-001',
    rate_bp: 24,
    rate_display: formatBp(24),
    status: 'EXPIRED',
    basis_no: 'CT-2026-09-05',
    effective_from: daysAgo(94),
    effective_to: daysAgo(23),
    submitted_by: 'ops.wang',
    approved_by: 'admin',
    executed_by: 'admin',
    created_at: daysAgo(95),
    has_pending: false
  },
  {
    version_no: 'PV-2026-0301-01',
    target_type: 'SP_PROFIT',
    target_no: 'SP20260001',
    target_name: 'A 公司（餐饮支付服务）',
    dimension: '公司',
    dimension_value: 'SP20260001',
    rate_bp: 15,
    rate_display: formatBp(15),
    status: 'EFFECTIVE',
    basis_no: 'HT-2026-0301',
    effective_from: daysAgo(282),
    effective_to: null,
    submitted_by: 'ops.wang',
    approved_by: 'admin',
    executed_by: 'admin',
    created_at: daysAgo(283),
    has_pending: false
  },
  {
    version_no: 'PV-2026-1012-02',
    target_type: 'SP_PROFIT',
    target_no: 'SP20260003',
    target_name: 'C 公司（美业连锁）',
    dimension: '公司',
    dimension_value: 'SP20260003',
    rate_bp: 12,
    rate_display: formatBp(12),
    status: 'REJECTED',
    basis_no: 'HT-2026-1012',
    effective_from: daysAgo(56),
    effective_to: null,
    submitted_by: 'ops.wang',
    approved_by: null,
    executed_by: null,
    created_at: daysAgo(57),
    has_pending: false
  },
  {
    version_no: 'RV-2026-1208-07',
    target_type: 'MERCHANT',
    target_no: 'M202600002',
    target_name: '李四奶茶店',
    dimension: '场景',
    dimension_value: 'FACE_PAY 刷脸',
    rate_bp: 45,
    rate_display: formatBp(45),
    status: 'DRAFT',
    basis_no: '',
    effective_from: daysAgo(-3),
    effective_to: null,
    submitted_by: 'sp.a.admin',
    approved_by: null,
    executed_by: null,
    created_at: minutesAgo(30),
    has_pending: false
  }
]

// ------------------------------------------------------------- 服务商分润

export const SP_PROFITS: readonly SpProfitView[] = SERVICE_PROVIDERS.map((sp, index) => {
  const profitBp = [15, 13, 12][index] ?? 12
  const allocatedBp = [9, 4, 3][index] ?? 0
  return {
    sp_no: sp.sp_no,
    sp_name: sp.sp_name,
    profit_bp: profitBp,
    profit_display: formatBp(profitBp),
    version_no: index === 0 ? 'PV-2026-0301-01' : `PV-2026-0${index + 4}01-0${index + 1}`,
    effective_from: daysAgo(120 + index * 30),
    contract_no: `HT-2026-0${index + 3}01`,
    allocated_bp: allocatedBp
  }
})

// ------------------------------------------------------------- 代理分润

export const AGENT_PROFITS: readonly AgentProfitItem[] = [
  {
    agent_no: 'AG-SP20260001-01',
    agent_name: 'A 公司 · 华东代理',
    sp_no: 'SP20260001',
    level: 2,
    profit_bp: 9,
    profit_display: formatBp(9),
    parent_agent_no: null,
    kind: 'AGENT',
    reward_rule: null
  },
  {
    agent_no: 'AG-SP20260001-02',
    agent_name: 'A 公司 · 上海二级',
    sp_no: 'SP20260001',
    level: 3,
    profit_bp: 5,
    profit_display: formatBp(5),
    parent_agent_no: 'AG-SP20260001-01',
    kind: 'AGENT',
    reward_rule: null
  },
  {
    agent_no: 'PM-SP20260001-01',
    agent_name: '推广员 · 陈推广',
    sp_no: 'SP20260001',
    level: 0,
    profit_bp: 0,
    profit_display: '不计比率',
    parent_agent_no: null,
    kind: 'PROMOTER',
    reward_rule: '按新增商户首月手续费的 20% 一次性计酬，不进比率链'
  },
  {
    agent_no: 'AG-SP20260002-01',
    agent_name: 'B 公司 · 华南代理',
    sp_no: 'SP20260002',
    level: 2,
    profit_bp: 4,
    profit_display: formatBp(4),
    parent_agent_no: null,
    kind: 'AGENT',
    reward_rule: null
  },
  {
    agent_no: 'AG-SP20260003-01',
    agent_name: 'C 公司 · 直属代理',
    sp_no: 'SP20260003',
    level: 2,
    profit_bp: 3,
    profit_display: formatBp(3),
    parent_agent_no: null,
    kind: 'AGENT',
    reward_rule: null
  }
]

// ------------------------------------------------------------- 试算

/** 试算：不落库、不产生版本（§5.7.3 第 1 步）。回算三项：恒等式 / 手续费变化 / 受影响单量。 */
export function trialRate(payload: {
  target_type: string
  target_no: string
  target_rate_bp: number
}): RateTrialResult {
  const rate = MERCHANT_RATES.find((row) => row.mch_no === payload.target_no)
  const costBp = rate?.min_cost_bp ?? 20
  const spProfitBp = rate?.sp_profit_bp ?? 15
  const targetBp = Number(payload.target_rate_bp)
  // 试算时留存由前三项推导，所以恒等式天然成立；
  // 真正的拦截点是"低于号源最低成本"与"高于合同上限"（§5.7.4）。
  const keepBp = targetBp - costBp - spProfitBp

  const belowCost = targetBp < costBp
  const aboveCap = rate ? targetBp > rate.self_max_bp : false
  const deltaBp = targetBp - (rate?.rate_bp ?? targetBp)

  const reason = belowCost
    ? `低于号源最低成本 ${formatBp(costBp)}，平台会亏钱`
    : aboveCap
      ? `高于合同约定最高费率 ${formatBp(rate?.self_max_bp ?? 0)}，需走平台审批`
      : ''

  return {
    holds: !belowCost && !aboveCap,
    reason,
    composed_bp: costBp + spProfitBp + keepBp,
    platform_keep_bp: keepBp,
    platform_keep_display: formatBp(keepBp),
    monthly_fee_delta_bp: deltaBp,
    monthly_fee_delta_display: `${deltaBp > 0 ? '+' : ''}${formatBp(deltaBp)}`,
    monthly_fee_delta_amount_display: trialFeeDelta(payload.target_no, targetBp).display,
    affected_order_count: 428,
    min_cost_bp: costBp,
    min_cost_display: formatBp(costBp)
  }
}

/** 试算的月均手续费变化（金额），单独给，避免在模板里算钱（H2）。 */
export function trialFeeDelta(mchNo: string, targetBp: number): { display: string; count: number } {
  const rate = MERCHANT_RATES.find((row) => row.mch_no === mchNo)
  const baseBp = rate?.rate_bp ?? targetBp
  const deltaBp = targetBp - baseBp
  // 月均交易额取种子里的结算单 gross（1864200 分），整数乘除一次，不在页面做。
  const monthlyGrossFen = 1864200
  const deltaFen = Math.round((monthlyGrossFen * deltaBp) / 10000)
  return { display: formatFen(deltaFen), count: 428 }
}

// ------------------------------------------------------------- 提交 / 生效 / 回滚

export function submitRate(payload: {
  target_type: string
  target_no: string
  target_rate_bp: number
  basis_no: string
  effective_time: string
  urgent?: boolean
  urgent_reason?: string
}): RateSubmitResult {
  const rate = MERCHANT_RATES.find((row) => row.mch_no === payload.target_no)
  const versionNo = `RV-2026-1208-${String(RATE_VERSIONS.length + 1).padStart(2, '0')}`
  const basis = payload.basis_no || BASIS_BY_TARGET[payload.target_type] || ''

  return {
    version_no: versionNo,
    status: payload.urgent ? 'PENDING_EFFECT' : 'APPROVING',
    approval_no: `APV20261208${String(RATE_VERSIONS.length + 1).padStart(3, '0')}`,
    notice: payload.urgent
      ? '紧急调价已双人确认并落库，生效时点起新订单按新费率快照计算；历史订单不重算'
      : `已提交审批（审批单 ${`APV20261208${String(RATE_VERSIONS.length + 1).padStart(3, '0')}`}）。` +
        '审批通过只代表允许执行，需再走一次「生效」入库；费率确认书 ' +
        `${basis || '（未填）'}；当前商户费率 ${rate?.rate_display ?? '—'}`
  }
}

export function effectVersion(versionNo: string): {
  version_no: string
  status: RateVersion['status']
  effective_from: string
} {
  return { version_no: versionNo, status: 'EFFECTIVE', effective_from: minutesAgo(0) }
}

export function rollbackVersion(versionNo: string): {
  version_no: string
  rollback_from: string
  status: RateVersion['status']
} {
  return {
    version_no: `RV-2026-1208-R${String(RATE_VERSIONS.length).padStart(2, '0')}`,
    rollback_from: versionNo,
    status: 'APPROVING'
  }
}

/** 批量调价：任一对象失败即整单拒绝（§5.7.6）。 */
export function submitBatch(payload: {
  scope: string
  scope_value: string
  target_rate_bp: number
}): BatchRateResult {
  const targets = MERCHANTS.filter((row) =>
    payload.scope === 'SP_ALL' ? row.sp_no === payload.scope_value : row.category_code.startsWith('5')
  )
  const rejected = targets
    .map((row) => {
      const rate = MERCHANT_RATES.find((item) => item.mch_no === row.mch_no)
      const minCost = rate?.min_cost_bp ?? 20
      if (Number(payload.target_rate_bp) < minCost) {
        return {
          mch_no: row.mch_no,
          reason: `目标费率 ${formatBp(Number(payload.target_rate_bp))} 低于该商户最低成本 ${formatBp(minCost)}`
        }
      }
      return null
    })
    .filter((item): item is { mch_no: string; reason: string } => item !== null)

  return {
    approval_no: rejected.length > 0 ? '' : `APV20261208B${String(targets.length).padStart(3, '0')}`,
    total: targets.length,
    // 整单拒绝时 accepted 必须为 0 —— 不做"成功一部分"
    accepted: rejected.length > 0 ? 0 : targets.length,
    rejected,
    all_or_nothing: true
  }
}

/** 保存代理分润链：复用与界面同一套校验函数。 */
export function saveAgentChain(payload: {
  sp_no: string
  rules: readonly { agent_no: string; profit_bp: number }[]
}): { ok: boolean; allocated_bp: number; remain_bp: number; violations: readonly string[] } {
  const sp = SP_PROFITS.find((row) => row.sp_no === payload.sp_no)
  const spProfitBp = sp?.profit_bp ?? 15

  const baseRules = AGENT_PROFITS.filter((row) => row.sp_no === payload.sp_no && row.kind === 'AGENT')
  const merged: AgentProfitRule[] = baseRules.map((row) => {
    const patch = payload.rules.find((item) => item.agent_no === row.agent_no)
    return {
      agent_no: row.agent_no,
      agent_name: row.agent_name,
      level: row.level as AgentProfitRule['level'],
      profit_bp: patch ? Number(patch.profit_bp) : row.profit_bp,
      parent_agent_no: row.parent_agent_no
    }
  })

  const result = checkAgentChain(merged, spProfitBp)
  return {
    ok: result.ok,
    allocated_bp: result.allocated_bp,
    remain_bp: result.remain_bp,
    violations: result.violations.map((item) => item.message)
  }
}
