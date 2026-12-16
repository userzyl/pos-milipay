/**
 * 状态字典（02/13 §5）。
 *
 * 只做“代码 → 中文/色调”的展示映射，不定义状态机。
 * 未知状态必须原样显示代码，绝不映射为“失败”（F10 禁止清单 #7、F11 §6.3）。
 */

export type StatusTone = 'success' | 'processing' | 'warning' | 'error' | 'default'

export interface StatusView {
  readonly code: string
  readonly label: string
  readonly tone: StatusTone
}

export type StatusKind =
  | 'payment'
  | 'refund'
  | 'settlement'
  | 'profit'
  | 'payout'
  | 'applyment'
  | 'merchant'
  | 'serviceProvider'
  | 'contract'
  | 'deposit'
  | 'channel'
  | 'qualification'
  | 'disposition'
  | 'qrcode'
  | 'source'
  | 'routeRule'
  | 'riskRule'
  | 'saasPlan'
  | 'saasBill'
  | 'renewalStage'
  | 'split'
  | 'recon'
  | 'reconDiff'
  | 'adjust'
  | 'invoice'
  | 'approval'
  | 'notify'
  | 'abnormal'
  | 'dispute'
  | 'ticket'
  | 'app'
  | 'secret'
  | 'legalHold'
  | 'account'
  | 'exportTask'
  | 'tenant'
  | 'tenantAdmission'

type StatusEntry = { readonly label: string; readonly tone: StatusTone }
type StatusDictionary = Readonly<Record<string, StatusEntry>>

const PAYMENT: StatusDictionary = {
  INIT: { label: '已创建', tone: 'default' },
  PAYING: { label: '支付中', tone: 'processing' },
  /**
   * 渠道未给出终态（业务层 G2、需求 §18.2 硬规则 2）。
   *
   * 必须映射为「处理中」而不是留空或显示英文代码：`UNKNOWN` 不是失败，
   * 只是"还没收敛"。显示成「失败」会让用户重复付款，显示成英文代码则等于没解释。
   */
  UNKNOWN: { label: '处理中', tone: 'warning' },
  /* 接口还会返回 PROCESSING / PENDING：前者=渠道已受理未回执，
   * 后者=等待发起。二者都不是终态，不能判失败。 */
  PROCESSING: { label: '支付中', tone: 'processing' },
  PENDING: { label: '待支付', tone: 'processing' },
  SUCCESS: { label: '支付成功', tone: 'success' },
  FAILED: { label: '支付失败', tone: 'error' },
  CLOSED: { label: '已关闭', tone: 'default' },
  PARTIAL_REFUNDED: { label: '部分退款', tone: 'warning' },
  REFUNDED: { label: '已退款', tone: 'default' }
}

const REFUND: StatusDictionary = {
  APPLIED: { label: '已申请', tone: 'processing' },
  APPROVING: { label: '审核中', tone: 'processing' },
  PROCESSING: { label: '退款中', tone: 'processing' },
  SUCCESS: { label: '退款成功', tone: 'success' },
  FAILED: { label: '退款失败', tone: 'error' },
  CLOSED: { label: '已关闭', tone: 'default' }
}

const SETTLEMENT: StatusDictionary = {
  PENDING: { label: '待结算', tone: 'warning' },
  CALCULATED: { label: '已计算', tone: 'processing' },
  CONFIRMED: { label: '已确认', tone: 'processing' },
  PAID: { label: '已结算', tone: 'success' },
  /**
   * 被差异阻断（需求 §11）：有未处置的差异时结算单停在 BLOCKED。
   * 它不是"失败"，是"等差异处置完才能继续"——所以用 warning 而不是 error。
   */
  BLOCKED: { label: '差异阻断', tone: 'warning' }
}

const PAYOUT: StatusDictionary = {
  DRAFT: { label: '草稿', tone: 'default' },
  REVIEWED: { label: '已复核', tone: 'processing' },
  SUBMITTED: { label: '已提交', tone: 'processing' },
  PAID: { label: '已打款', tone: 'success' },
  REJECTED: { label: '已拒绝', tone: 'error' }
}

const APPLYMENT: StatusDictionary = {
  DRAFT: { label: '草稿', tone: 'default' },
  INCOMPLETE: { label: '待补全', tone: 'warning' },
  SUBMITTED: { label: '已提交', tone: 'processing' },
  PENDING_CONFIRM: { label: '待确认', tone: 'processing' },
  PENDING_SIGN: { label: '待签约', tone: 'processing' },
  REVIEWING: { label: '审核中', tone: 'processing' },
  REPORTING: { label: '报送中', tone: 'processing' },
  SUPPLEMENT: { label: '待补件', tone: 'warning' },
  APPROVED: { label: '已通过', tone: 'success' },
  ACTIVATED: { label: '已激活', tone: 'success' },
  REJECTED: { label: '已驳回', tone: 'error' },
  BACKFILLED: { label: '已回填', tone: 'processing' },
  OPENED: { label: '已开通', tone: 'success' },
  PENDING: { label: '待审核', tone: 'processing' },
  PASSED: { label: '已通过', tone: 'success' }
}

/**
 * 租户生命周期（04 §5 第 27 行）：TRIAL/ACTIVE/ARREARS/FROZEN/CLOSED。
 * 准入未通过为“拒绝”，另列在 tenantAdmission，不与租户/商户生命周期混用。
 */
const TENANT: StatusDictionary = {
  TRIAL: { label: '试用', tone: 'warning' },
  ACTIVE: { label: '正式', tone: 'success' },
  ARREARS: { label: '欠费', tone: 'warning' },
  FROZEN: { label: '冻结', tone: 'warning' },
  CLOSED: { label: '注销', tone: 'default' }
}

/** 准入结论单独成典：REJECTED 不写入 tenant，避免与商户状态混用。 */
const TENANT_ADMISSION: StatusDictionary = {
  PENDING: { label: '待审核', tone: 'warning' },
  APPROVED: { label: '已通过', tone: 'success' },
  REJECTED: { label: '拒绝', tone: 'error' }
}

const INVOICE: StatusDictionary = {
  APPLIED: { label: '已申请', tone: 'processing' },
  APPROVING: { label: '审核中', tone: 'processing' },
  ISSUED: { label: '已开具', tone: 'success' },
  DELIVERED: { label: '已交付', tone: 'success' },
  RED_FLUSHED: { label: '已红冲', tone: 'warning' },
  VOIDED: { label: '已作废', tone: 'default' }
}

const APPROVAL: StatusDictionary = {
  TO_SUBMIT: { label: '待提交', tone: 'default' },
  APPROVING: { label: '审批中', tone: 'processing' },
  APPROVED: { label: '已通过', tone: 'success' },
  REJECTED: { label: '已驳回', tone: 'error' },
  EXECUTED: { label: '已执行', tone: 'success' }
}

const RECON: StatusDictionary = {
  INIT: { label: '已生成', tone: 'processing' },
  MATCHED: { label: '比对中', tone: 'processing' },
  DIFF_PENDING: { label: '有差异', tone: 'warning' },
  CLOSED: { label: '已关闭', tone: 'default' }
}

const PROFIT: StatusDictionary = SETTLEMENT

const MERCHANT: StatusDictionary = {
  APPLYING: { label: '待开通', tone: 'warning' },
  /**
   * 直连商户建档完成但未签约（需求 §7.1.1 硬规则 2）。
   *
   * 必须与 `ACTIVE` 分开：建档后商户可登录但**不能下单**，
   * 若映射成"已开通"，运营会以为已经能收款。
   */
  PENDING_SIGN: { label: '待签约', tone: 'processing' },
  SIGNED: { label: '已签约', tone: 'processing' },
  ACTIVE: { label: '已开通', tone: 'success' },
  SUSPENDED: { label: '已停用', tone: 'warning' },
  CLEARED: { label: '已注销', tone: 'default' },
  /** 直连注销后服务端给 `CLOSED`（间连注销用 `CLEARED`），两者都表示已注销。 */
  CLOSED: { label: '已注销', tone: 'default' }
}

const SERVICE_PROVIDER: StatusDictionary = {
  ENABLED: { label: '启用', tone: 'success' },
  /**
   * `ACTIVE` / `SUSPENDED` / `TRIAL` 是接口实际返回的码。
   *
   * 原先字典只有 ENABLED/DISABLED/CLEARED，导致服务商列表的状态列在页面上
   * 直接把 `ACTIVE` 显示出来（字典未命中 → 原样返回）。
   * 服务商有"试用期"这个独立阶段，不能并进 ENABLED——
   * 试用期内功能受限，把它显示成"启用"会让运营以为可以正常结算。
   */
  ACTIVE: { label: '启用', tone: 'success' },
  TRIAL: { label: '试用中', tone: 'processing' },
  SUSPENDED: { label: '已暂停', tone: 'warning' },
  DISABLED: { label: '停用', tone: 'warning' },
  CLEARED: { label: '清退', tone: 'default' }
}

const CONTRACT: StatusDictionary = {
  SIGNING: { label: '审批中', tone: 'processing' },
  EFFECTIVE: { label: '已生效', tone: 'success' },
  EXPIRED: { label: '已到期', tone: 'warning' },
  TERMINATED: { label: '已终止', tone: 'default' }
}

const DEPOSIT: StatusDictionary = {
  ACTIVE: { label: '已缴', tone: 'success' },
  FROZEN: { label: '冻结中', tone: 'warning' },
  REFUNDED: { label: '已退还', tone: 'default' }
}

/** 资质台账（需求 §6.12）：到期是硬约束，`EXPIRING` 必须显式成"即将到期"而不是英文。 */
const QUALIFICATION: StatusDictionary = {
  VALID: { label: '有效', tone: 'success' },
  EXPIRING: { label: '即将到期', tone: 'warning' },
  EXPIRED: { label: '已过期', tone: 'error' },
  PENDING_REVIEW: { label: '待审核', tone: 'processing' },
  REJECTED: { label: '已驳回', tone: 'error' }
}

/** 收款码（需求 §4、§18.1）：只有"能扫/不能扫"两态，与号源的多态生命周期不同。 */
const QRCODE: StatusDictionary = {
  ACTIVE: { label: '启用中', tone: 'success' },
  DISABLED: { label: '已停用', tone: 'default' },
  REVOKED: { label: '已撤销', tone: 'error' }
}

/** 风险处置（需求 §12.3）：生效中与已解除必须可区分，不能都显示成"正常"。 */
const DISPOSITION: StatusDictionary = {
  ACTIVE: { label: '生效中', tone: 'warning' },
  RELEASED: { label: '已解除', tone: 'success' },
  REVOKED: { label: '已撤销', tone: 'default' },
  EXPIRED: { label: '已到期', tone: 'default' }
}

const CHANNEL: StatusDictionary = {
  ONLINE: { label: '在线', tone: 'success' },
  OFFLINE: { label: '已下线', tone: 'default' },
  MAINTAIN: { label: '维护中', tone: 'warning' },
  /* 维护窗口页用 PLANNED 表示"已排期未生效"，它不是渠道的收款状态 */
  PLANNED: { label: '计划中', tone: 'processing' }
}

const SOURCE: StatusDictionary = {
  /* 号源分配视图里状态是 ACTIVE（可分配）；与 EFFECTIVE 属同一套语义分组 */
  ACTIVE: { label: '可用', tone: 'success' },
  OFFLINE_DISABLED: { label: '已停用', tone: 'default' },
  NOT_EFFECTIVE: { label: '未生效', tone: 'default' },
  EFFECTIVE: { label: '已生效', tone: 'success' },
  WARNING: { label: '预警', tone: 'warning' },
  SUSPENDED: { label: '已停用', tone: 'warning' },
  OFFLINE: { label: '已下线', tone: 'default' }
}

const ROUTE_RULE: StatusDictionary = {
  DRAFT: { label: '草稿', tone: 'default' },
  /**
   * 接口实际返回 ENABLED/DISABLED，而字典只登记了 EFFECTIVE/EXPIRED ——
   * 未命中时会原样显示英文码。两套码并存是历史原因（规则引擎叫 enabled，
   * 运营口径叫"生效中"），所以两组都登记，语义对齐。
   */
  ENABLED: { label: '生效中', tone: 'success' },
  DISABLED: { label: '已停用', tone: 'default' },
  EFFECTIVE: { label: '生效中', tone: 'success' },
  EXPIRED: { label: '已失效', tone: 'default' }
}

const RISK_RULE: StatusDictionary = {
  ENABLED: { label: '启用', tone: 'success' },
  DISABLED: { label: '停用', tone: 'default' },
  EFFECTIVE: { label: '生效中', tone: 'success' },
  EXPIRED: { label: '已失效', tone: 'default' }
}

const SAAS_PLAN: StatusDictionary = {
  ACTIVE: { label: '启用', tone: 'success' },
  RETIRED: { label: '已退役', tone: 'default' }
}

const SAAS_BILL: StatusDictionary = {
  UNPAID: { label: '待支付', tone: 'warning' },
  OVERDUE: { label: '已逾期', tone: 'error' },
  PAID: { label: '已支付', tone: 'success' },
  VOID: { label: '已作废', tone: 'default' }
}

const RENEWAL_STAGE: StatusDictionary = {
  D7: { label: '7 天内', tone: 'error' },
  D30: { label: '30 天内', tone: 'warning' },
  D90: { label: '90 天内', tone: 'processing' }
}

const SPLIT: StatusDictionary = {
  CREATED: { label: '已创建', tone: 'default' },
  SENT: { label: '已发送', tone: 'processing' },
  ACCEPTED: { label: '已受理', tone: 'processing' },
  SUCCESS: { label: '成功', tone: 'success' },
  FAILED: { label: '失败', tone: 'error' },
  REVERSING: { label: '回退中', tone: 'processing' },
  REVERSED: { label: '已回退', tone: 'default' },
  PARTIAL_REVERSED: { label: '部分回退', tone: 'warning' },
  UNFROZEN: { label: '已解冻', tone: 'default' },
  MANUAL: { label: '人工处理', tone: 'warning' }
}

const RECON_DIFF: StatusDictionary = {
  OPEN: { label: '待处置', tone: 'warning' },
  HANDLING: { label: '处置中', tone: 'processing' },
  RESOLVED: { label: '已处置', tone: 'success' },
  CLOSED: { label: '已关闭', tone: 'default' },
  /*
   * 差异池接口实际用 PENDING/PROCESSING/IGNORED/ESCALATED，
   * 与 OPEN/HANDLING/RESOLVED 是两套码（历史原因：池子先做，状态机后统一）。
   * 两组都登记，语义一一对应，避免页面回退成英文码。
   */
  PENDING: { label: '待处置', tone: 'warning' },
  PROCESSING: { label: '处置中', tone: 'processing' },
  IGNORED: { label: '已忽略', tone: 'default' },
  ESCALATED: { label: '已升级', tone: 'error' }
}

const ADJUST: StatusDictionary = {
  PENDING: { label: '待提交', tone: 'default' },
  REVIEWED: { label: '已复核', tone: 'processing' },
  EXECUTED: { label: '已生效', tone: 'success' },
  REJECTED: { label: '已拒绝', tone: 'error' }
}

const NOTIFY: StatusDictionary = {
  PENDING: { label: '待发送', tone: 'warning' },
  SENDING: { label: '发送中', tone: 'processing' },
  SENT: { label: '已发送', tone: 'success' },
  DEAD: { label: '死信', tone: 'error' }
}

const ABNORMAL: StatusDictionary = {
  OPEN: { label: '待处置', tone: 'warning' },
  HANDLING: { label: '处置中', tone: 'processing' },
  RESOLVED: { label: '已处置', tone: 'success' },
  CLOSED: { label: '已关闭', tone: 'default' },
  /*
   * 异常池接口实际返回的是 PROCESSING / PENDING / UNKNOWN（与支付状态同套码），
   * 而不是 OPEN/HANDLING/RESOLVED。两套并存属于契约不一致：
   * 这里登记别名让页面不露英文，同时保留原语义分组
   * （PENDING=待处置、PROCESSING=处置中、UNKNOWN=结果未定）。
   */
  PENDING: { label: '待处置', tone: 'warning' },
  PROCESSING: { label: '处置中', tone: 'processing' },
  UNKNOWN: { label: '结果未知', tone: 'warning' }
}

const DISPUTE: StatusDictionary = {
  OPEN: { label: '已登记', tone: 'warning' },
  HANDLING: { label: '举证中', tone: 'processing' },
  CLOSED: { label: '已结案', tone: 'default' }
}

const TICKET: StatusDictionary = {
  OPEN: { label: '待受理', tone: 'warning' },
  HANDLING: { label: '处理中', tone: 'processing' },
  WAITING: { label: '待补充', tone: 'warning' },
  RESOLVED: { label: '已解决', tone: 'success' },
  CLOSED: { label: '已关闭', tone: 'default' }
}

const APP: StatusDictionary = {
  ACTIVE: { label: '启用', tone: 'success' },
  ENABLED: { label: '启用', tone: 'success' },
  DISABLED: { label: '停用', tone: 'warning' }
}

const SECRET: StatusDictionary = {
  ACTIVE: { label: '生效', tone: 'success' },
  ROTATING: { label: '轮换中', tone: 'warning' },
  EXPIRED: { label: '已失效', tone: 'default' }
}

const LEGAL_HOLD: StatusDictionary = {
  ACTIVE: { label: '保全中', tone: 'warning' },
  RELEASED: { label: '已解除', tone: 'default' }
}

const ACCOUNT: StatusDictionary = {
  ACTIVE: { label: '正常', tone: 'success' },
  DISABLED: { label: '停用', tone: 'warning' }
}

/** 导出任务：PENDING/RUNNING/DONE/FAILED/EXPIRED（26 §export_task）。 */
const EXPORT_TASK: StatusDictionary = {
  PENDING: { label: '排队中', tone: 'processing' },
  RUNNING: { label: '生成中', tone: 'processing' },
  DONE: { label: '可下载', tone: 'success' },
  FAILED: { label: '生成失败', tone: 'error' },
  EXPIRED: { label: '已过期', tone: 'default' }
}

const DICTIONARIES: Readonly<Record<StatusKind, StatusDictionary>> = {
  payment: PAYMENT,
  refund: REFUND,
  settlement: SETTLEMENT,
  profit: PROFIT,
  payout: PAYOUT,
  applyment: APPLYMENT,
  merchant: MERCHANT,
  serviceProvider: SERVICE_PROVIDER,
  contract: CONTRACT,
  deposit: DEPOSIT,
  channel: CHANNEL,
  qualification: QUALIFICATION,
  disposition: DISPOSITION,
  qrcode: QRCODE,
  source: SOURCE,
  routeRule: ROUTE_RULE,
  riskRule: RISK_RULE,
  saasPlan: SAAS_PLAN,
  saasBill: SAAS_BILL,
  renewalStage: RENEWAL_STAGE,
  split: SPLIT,
  recon: RECON,
  reconDiff: RECON_DIFF,
  adjust: ADJUST,
  invoice: INVOICE,
  approval: APPROVAL,
  notify: NOTIFY,
  abnormal: ABNORMAL,
  dispute: DISPUTE,
  ticket: TICKET,
  app: APP,
  secret: SECRET,
  legalHold: LEGAL_HOLD,
  account: ACCOUNT,
  exportTask: EXPORT_TASK,
  tenant: TENANT,
  tenantAdmission: TENANT_ADMISSION
}

/** 解析状态。未知代码原样返回，色调为 default，不判失败。 */
export function resolveStatus(kind: StatusKind, code: string | null | undefined): StatusView {
  const value = code?.trim()
  if (!value) {
    return { code: '', label: '—', tone: 'default' }
  }
  const entry = DICTIONARIES[kind][value]
  if (!entry) {
    return { code: value, label: value, tone: 'default' }
  }
  return { code: value, label: entry.label, tone: entry.tone }
}
