import { formatFen, statusLabel } from '@pos-web/shared'
import type {
  ChainNode,
  ChainNodeState,
  ChannelSplitItem,
  ExceptionState,
  WorkbenchException,
  WorkbenchKpi,
  WorkbenchSnapshot,
  WorkbenchSuccess,
  WorkbenchTodo,
  WorkbenchTrend,
  WorkbenchTrendPoint
} from '../workbench'
import {
  APPROVALS,
  CHANNELS,
  DIRECT_MERCHANTS,
  FIXTURE_NOW,
  MERCHANTS,
  ORDERS,
  RECON_DIFFS,
  SERVICE_PROVIDERS,
  SETTLEMENTS,
  SOURCES,
  daysAgo,
  minutesAgo
} from './seed'

/**
 * 工作台聚合（对齐需求 §1.4 P0 九节点）。
 *
 * 三条纪律：
 * 1. **聚合放在这里，不放组件**——页面拿到的是可直接渲染的结论；
 * 2. 金额只做整数分求和，展示串一律用 `formatFen`（H2：页面不算钱）；
 * 3. 每个节点必须能回答"这一环现在卡在哪、点进去看什么"，
 *    不给"暂无数据"式的空指标（视觉规范 P6）。
 */

const DAY_MS = 86_400_000

/** 距固定演示时刻的天数；负数表示已过期。日期串与 ISO 串都接受。 */
function daysUntil(date: string): number {
  if (!date) return Number.NaN
  const target = Date.parse(date.includes('T') ? date : `${date}T00:00:00+08:00`)
  if (Number.isNaN(target)) return Number.NaN
  return Math.round((target - FIXTURE_NOW.getTime()) / DAY_MS)
}

/**
 * 节点状态收敛规则：**先看资金风险，再看体验问题**。
 *
 * 一个节点同时命中多档时取最严重的那档——工作台的价值是"先看最坏的"，
 * 不是"平均一下看起来还行"。
 */
function severity(states: readonly ChainNodeState[]): ChainNodeState {
  if (states.includes('error')) return 'error'
  if (states.includes('alert')) return 'alert'
  return 'healthy'
}

// ------------------------------------------------ 共用派生集合（一次算清）

const paidToday = ORDERS.filter(
  (row) => row.created_at >= daysAgo(1) && (row.status === 'SUCCESS' || row.status === 'REFUNDED')
)
const todayOrders = ORDERS.filter((row) => row.created_at >= daysAgo(1))
const inTransitOrders = ORDERS.filter(
  (row) => row.status === 'PROCESSING' || row.status === 'UNKNOWN'
)
const unknownOrders = ORDERS.filter((row) => row.status === 'UNKNOWN')
const failedOrders = ORDERS.filter((row) => row.status === 'FAILED')

const calculatedSettle = SETTLEMENTS.filter((row) => row.status === 'CALCULATED')
const confirmedSettle = SETTLEMENTS.filter((row) => row.status === 'CONFIRMED')
const blockedSettle = SETTLEMENTS.filter((row) => row.status === 'BLOCKED')

const openDiffs = RECON_DIFFS.filter((row) => row.status === 'PENDING')
const overdueDiffs = openDiffs.filter((row) => Date.parse(row.deadline_at) < FIXTURE_NOW.getTime())

const pendingApply = MERCHANTS.filter((row) => row.apply_status === 'PENDING')
const suspendedMch = MERCHANTS.filter((row) => row.status === 'SUSPENDED')

const onlineSources = SOURCES.filter((row) => row.status === 'EFFECTIVE')
const warnSources = SOURCES.filter((row) => row.status === 'WARNING')
const offlineSources = SOURCES.filter((row) => row.status === 'OFFLINE')
const notReadyChannels = CHANNELS.filter((row) => !row.adapter_ready)

const trialSps = SERVICE_PROVIDERS.filter((row) => row.status === 'TRIAL')
const suspendedSps = SERVICE_PROVIDERS.filter((row) => row.status === 'SUSPENDED')
const unsignedDirects = DIRECT_MERCHANTS.filter((row) => row.sign_status !== 'SIGNED')
const tenantCount = SERVICE_PROVIDERS.length + DIRECT_MERCHANTS.length

const expiringCreds = SOURCES.filter((row) => {
  const days = daysUntil(row.cert_expire_date)
  return !Number.isNaN(days) && days <= 30
})
const expiredCreds = expiringCreds.filter((row) => daysUntil(row.cert_expire_date) < 0)

const pendingApprovals = APPROVALS.filter(
  (row) => row.status === 'PENDING' || row.status === 'APPROVED_PENDING_EXEC'
)

// ------------------------------------------------------------------ KPI

function buildKpi(): readonly WorkbenchKpi[] {
  const amountFen = paidToday.reduce((total, row) => total + row.amount, 0)
  const pendingFen = [...calculatedSettle, ...confirmedSettle].reduce(
    (total, row) => total + row.net,
    0
  )
  const transitFen = inTransitOrders.reduce((total, row) => total + row.amount, 0)

  return [
    {
      key: 'today_amount',
      label: '今日交易额',
      value: formatFen(amountFen),
      unit: '元',
      hint: `成功 ${paidToday.length} 笔，占今日 ${todayOrders.length} 笔下单`,
      tone: 'neutral'
    },
    {
      key: 'success_count',
      label: '成功笔数',
      value: String(paidToday.length),
      unit: '笔',
      hint: todayOrders.length > 0 ? `今日累计下单 ${todayOrders.length} 笔` : '今日还没有下单',
      tone: 'up'
    },
    {
      key: 'pending_settle',
      label: '待结算',
      value: formatFen(pendingFen),
      unit: '元',
      hint:
        blockedSettle.length > 0
          ? `${calculatedSettle.length + confirmedSettle.length} 张待处理，另有 ${blockedSettle.length} 张被差异阻断`
          : `${calculatedSettle.length + confirmedSettle.length} 张结算单待确认`,
      tone: blockedSettle.length > 0 ? 'warn' : 'neutral'
    },
    {
      key: 'in_transit',
      label: '在途',
      value: formatFen(transitFen),
      unit: '元',
      hint: `${inTransitOrders.length} 笔已受理未收敛，需查单`,
      tone: inTransitOrders.length > 0 ? 'warn' : 'neutral'
    }
  ]
}

// ------------------------------------------------------------------ 九节点

function buildChain(): readonly ChainNode[] {
  return [
    {
      node_no: 1,
      name: '租户开通',
      state: severity([suspendedSps.length > 0 ? 'alert' : 'healthy']),
      metric: `${tenantCount} 家主体`,
      detail:
        suspendedSps.length > 0
          ? `${suspendedSps.length} 家服务商已停用（${suspendedSps.map((row) => row.sp_no).join('、')}），其存量交易仍须履约`
          : `${trialSps.length} 家试用中，其余均为正式租户`,
      target_path: '/admin/saas/tenants',
      target_label: '租户生命周期'
    },
    {
      node_no: 2,
      name: '渠道号源',
      state: severity([
        warnSources.length > 0 || offlineSources.length > 0 ? 'alert' : 'healthy',
        notReadyChannels.length > 0 ? 'alert' : 'healthy'
      ]),
      metric: `${onlineSources.length} / ${SOURCES.length} 个号源在线`,
      detail:
        warnSources.length > 0
          ? `${warnSources.map((row) => row.source_no).join('、')} 额度或成功率预警；` +
            `${offlineSources.length} 个已下线；${notReadyChannels.length} 个渠道适配器未实现`
          : `${offlineSources.length} 个号源已下线，其余正常`,
      target_path: '/admin/channel/sources',
      target_label: '号源列表'
    },
    {
      node_no: 3,
      name: '商户进件',
      state: severity([
        pendingApply.length > 0 ? 'alert' : 'healthy',
        suspendedMch.length > 0 ? 'alert' : 'healthy',
        unsignedDirects.length > 0 ? 'alert' : 'healthy'
      ]),
      metric: `${pendingApply.length} 份待审核`,
      detail:
        pendingApply.length > 0
          ? `${pendingApply
              .map((row) => `${row.mch_name}（停在「${statusLabel('applyStep', String(row.apply_step))}」）`)
              .join('、')} 等渠道回执；回执未到不得判开通`
          : `${MERCHANTS.length} 家间连商户完成进件，${unsignedDirects.length} 家直连待签约`,
      target_path: '/admin/mch',
      target_label: '商户管理'
    },
    {
      node_no: 4,
      name: '应用密钥',
      state: 'healthy',
      metric: '2 个应用在线',
      detail: '密钥均未进入轮换窗口；IP 白名单为空的应用已停用，不会产生新单',
      target_path: '/admin/open/apps',
      target_label: '开放应用'
    },
    {
      node_no: 5,
      name: '下单路由',
      state: severity([unknownOrders.length > 0 ? 'alert' : 'healthy']),
      metric: `${todayOrders.length} 笔今日下单`,
      detail:
        unknownOrders.length > 0
          ? `${unknownOrders.length} 笔仍在处理中，路由快照已随单冻结，不得事后改判（G2）`
          : '路由五步全部命中，无号源被摘除',
      target_path: '/admin/route/rules',
      target_label: '路由规则'
    },
    {
      node_no: 6,
      name: '渠道回调',
      state: severity([unknownOrders.length > 0 ? 'error' : 'healthy']),
      metric: `${unknownOrders.length} 笔未收到回执`,
      detail:
        unknownOrders.length > 0
          ? `${unknownOrders.map((row) => row.pay_no).join('、')} 渠道已受理未回执，按梯度查单；` +
            '满 24 小时只能落"已忽略"，不得自动冲正'
          : '回调全部验签通过，无积压',
      target_path: '/admin/trade/orders',
      target_label: '交易流水'
    },
    {
      node_no: 7,
      name: '对账差错',
      state: severity([
        overdueDiffs.length > 0 ? 'error' : 'healthy',
        openDiffs.length > 0 ? 'alert' : 'healthy'
      ]),
      metric: `${openDiffs.length} 笔待处置`,
      detail:
        openDiffs.length === 0
          ? '全部差异已销账'
          : overdueDiffs.length > 0
            ? `${overdueDiffs.map((row) => row.diff_no).join('、')} 已超 24 小时处置时限，超时将自动落"已忽略"`
            : '差异均在处置时限内，处置后回写结算单附注',
      target_path: '/admin/finance/settlements',
      target_label: '结算与资金'
    },
    {
      node_no: 8,
      name: '结算分润',
      state: severity([
        blockedSettle.length > 0 ? 'alert' : 'healthy',
        calculatedSettle.length > 0 ? 'alert' : 'healthy'
      ]),
      metric: `${calculatedSettle.length + blockedSettle.length} 张待处理`,
      detail:
        blockedSettle.length > 0
          ? `${blockedSettle.map((row) => row.settle_no).join('、')} 因未处置差异被阻断，` +
            '有未处置差异的账期不得直接出结算单（§1.4 交接③）'
          : '结算单已确认，分润按公司层规则分配',
      target_path: '/admin/finance/settlements',
      target_label: '结算与资金'
    },
    {
      node_no: 9,
      name: '通知凭证',
      state: severity([
        expiredCreds.length > 0 ? 'error' : 'healthy',
        expiringCreds.length > 0 ? 'alert' : 'healthy'
      ]),
      metric: `${expiringCreds.length} 张证书临期`,
      detail:
        expiredCreds.length > 0
          ? `${expiredCreds.map((row) => row.source_no).join('、')} 证书已过期，该号源不得发起新交易`
          : expiringCreds.length > 0
            ? `${expiringCreds
                .map((row) => `${row.source_no}（${row.cert_expire_date}）`)
                .join('、')} 30 天内到期，到期前 30/15/7 天必须预警`
            : '证书与令牌均在有效期内',
      target_path: '/admin/channel/sources',
      target_label: '号源列表'
    }
  ]
}

// ------------------------------------------------------------------ 待办

function buildTodos(): readonly WorkbenchTodo[] {
  return [
    {
      key: 'apply',
      label: '商户进件待审核',
      count: pendingApply.length,
      permission: 'merchant.apply.review',
      path: '/admin/mch',
      hint: '审核只受理资料，不改变渠道侧报备状态'
    },
    {
      key: 'settle',
      label: '结算单待确认',
      count: calculatedSettle.length,
      permission: 'finance.settlement.confirm',
      path: '/admin/finance/settlements',
      hint: '仅「已计算」可确认，确认后进入划付'
    },
    {
      key: 'diff',
      label: '对账差异待处置',
      count: openDiffs.length,
      permission: 'finance.recon.diffhandle',
      path: '/admin/finance/settlements',
      hint: '同一差异不得二次销账，处置需留 before/after 快照'
    },
    {
      key: 'abnormal',
      label: '在途与处理中待收敛',
      count: inTransitOrders.length,
      permission: 'trade.abnormal.read',
      path: '/admin/trade/orders',
      hint: '处理中不是失败：只能查单，不得重试支付'
    },
    {
      key: 'approval',
      label: '审批单待处理',
      count: pendingApprovals.length,
      permission: 'gov.approval.read',
      path: '/admin/govern',
      hint: '审批通过 ≠ 已执行，需再走一次执行步骤'
    },
    {
      key: 'credential',
      label: '证书 30 天内到期',
      count: expiringCreds.length,
      permission: 'channel.credential.expiring',
      path: '/admin/channel/sources',
      hint: '到期即吊销，新旧并行期按渠道差异化'
    }
  ]
}

// ------------------------------------------------------------------ 最近异常

const EXCEPTION_STATE_RANK: Readonly<Record<ExceptionState, number>> = {
  unknown: 0,
  pending: 1,
  failed: 2
}

const DIFF_TYPE_LABEL: Readonly<Record<string, string>> = {
  AMOUNT_MISMATCH: '金额不符',
  CHANNEL_ONLY: '渠道有平台无（漏单）',
  PLATFORM_ONLY: '平台有渠道无（掉单）',
  FEE_MISMATCH: '手续费不符',
  STATUS_MISMATCH: '状态不符',
  DUPLICATE: '重复入账'
}

function buildExceptions(): readonly WorkbenchException[] {
  const unknowns: WorkbenchException[] = unknownOrders.map((row) => ({
    no: row.pay_no,
    kind: 'payment',
    status_code: 'UNKNOWN',
    state: 'unknown',
    title: `${row.mch_name} · ${row.channel_code} 已受理未回执`,
    amount_display: row.amount_display,
    occurred_at: row.created_at,
    owner: '待分配',
    path: '/admin/trade/orders'
  }))

  const diffs: WorkbenchException[] = openDiffs.map((row) => ({
    no: row.diff_no,
    kind: 'reconDiff',
    status_code: row.diff_type,
    state: 'pending',
    title: `${row.batch_no} · ${DIFF_TYPE_LABEL[row.diff_type] ?? row.diff_type}`,
    amount_display: row.diff_amount_display,
    occurred_at: row.first_seen_at,
    owner: row.handler ?? '财务（待认领）',
    path: '/admin/finance/settlements'
  }))

  const faileds: WorkbenchException[] = failedOrders.map((row) => ({
    no: row.pay_no,
    kind: 'payment',
    status_code: 'FAILED',
    state: 'failed',
    title: `${row.mch_name} · 渠道明确返回失败`,
    amount_display: row.amount_display,
    occurred_at: row.created_at,
    owner: '渠道运营',
    path: '/admin/trade/orders'
  }))

  // 处理中排最前：只看成功率会被未知态掩盖真实问题（需求 §8.1 原话）。
  // 同档内按发生时间倒序——最新发生的先看。
  return [...unknowns, ...diffs, ...faileds].sort((left, right) => {
    const rank = EXCEPTION_STATE_RANK[left.state] - EXCEPTION_STATE_RANK[right.state]
    if (rank !== 0) return rank
    return Date.parse(right.occurred_at) - Date.parse(left.occurred_at)
  })
}

// ------------------------------------------------------------------ 渠道分布

/**
 * 今日成功交易的渠道分布。
 *
 * 为什么放这块：右侧待办区在"待办恰好很少"的日子会留下大片空白，
 * 而工作台最不该出现的正是空白（视觉规范 P6）。这里补的是**真实结论**
 * （今天钱从哪几个渠道来、各有多少未回执），不是装饰性图表。
 */
function buildChannelSplit(): readonly ChannelSplitItem[] {
  const byChannel = new Map<
    string,
    { count: number; amountFen: number; unknown: number; total: number }
  >()
  for (const order of todayOrders) {
    const bucket = byChannel.get(order.channel_code) ?? {
      count: 0,
      amountFen: 0,
      unknown: 0,
      total: 0
    }
    bucket.total += 1
    if (order.status === 'SUCCESS' || order.status === 'REFUNDED') {
      bucket.count += 1
      bucket.amountFen += order.amount
    }
    if (order.status === 'UNKNOWN' || order.status === 'PROCESSING') {
      bucket.unknown += 1
    }
    byChannel.set(order.channel_code, bucket)
  }

  return [...byChannel.entries()]
    .map(([code, bucket]) => ({
      channel_code: code,
      channel_name: CHANNELS.find((row) => row.channel_code === code)?.channel_name ?? code,
      count: bucket.count,
      amount_display: formatFen(bucket.amountFen),
      unknown_count: bucket.unknown,
      total_count: bucket.total,
      success_rate:
        bucket.total === 0 ? '—' : `${((bucket.count / bucket.total) * 100).toFixed(1)}%`
    }))
    .sort((left, right) => right.count - left.count)
}

// ------------------------------------------------------------------ 趋势与成功率

/**
 * 今日分时交易趋势（最近 8 个整点小时）。
 *
 * 口径：只统计“钱真的到了”的单（成功 + 已退款）；fixtures 的订单都在今日，
 * 所以用分时而不是“近 7 日”，避免画出一条全 0 的假趋势。
 */
function buildTrend(): WorkbenchTrend {
  const HOUR_MS = 3_600_000
  const points: WorkbenchTrendPoint[] = []
  for (let offset = 7; offset >= 0; offset -= 1) {
    const end = FIXTURE_NOW.getTime() - offset * HOUR_MS
    const start = end - HOUR_MS
    const fen = ORDERS.filter((row) => {
      const at = Date.parse(row.created_at)
      return at >= start && at < end && (row.status === 'SUCCESS' || row.status === 'REFUNDED')
    }).reduce((total, row) => total + row.amount, 0)
    const hour = new Date(end)
    const label = `${String(hour.getHours()).padStart(2, '0')}:00`
    points.push({ label, display: formatFen(fen), value: fen })
  }
  return { title: '今日交易趋势（分时）', metric: '交易额（元）', points }
}

/**
 * 今日支付成功率。
 *
 * 分母刻意包含处理中与未知态：只算“成功 /（成功 + 失败）”会把未知态洗成成功，
 * 正是需求 §8.1 明确禁止的“被成功率掩盖真实问题”。
 */
function buildSuccess(): WorkbenchSuccess {
  const total = todayOrders.length
  const success = todayOrders.filter(
    (row) => row.status === 'SUCCESS' || row.status === 'REFUNDED'
  ).length
  const unknown = todayOrders.filter((row) => row.status === 'UNKNOWN').length
  const rate = total === 0 ? '—' : `${((success / total) * 100).toFixed(1)}%`
  return {
    rate,
    success,
    total,
    unknown,
    hint: '分母含处理中与未知态：只看成功/失败会把未知态洗成成功。'
  }
}

/** 工作台一次性快照：一次请求拿齐四块，避免首屏 4 个并发把后端打散。 */
export function buildWorkbenchSnapshot(): WorkbenchSnapshot {
  return {
    generated_at: minutesAgo(0),
    kpi: buildKpi(),
    chain: buildChain(),
    todos: buildTodos(),
    exceptions: buildExceptions(),
    channel_split: buildChannelSplit(),
    trend: buildTrend(),
    success: buildSuccess()
  }
}
