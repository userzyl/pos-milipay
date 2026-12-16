import { resolveStatus, type StatusKind } from '../status'
import {
  resolveFromDict,
  optionsOf,
  type Dict,
  type DictEntry,
  type DictRegistry,
  type DictTone,
  type DictView
} from './types'
import {
  ACCESS_MODE,
  APPLY_STEP,
  CHANGE_TYPE,
  CHANNEL_STATUS,
  CHANNEL_TYPE,
  ENABLE_STATUS,
  MERCHANT_CATEGORY,
  PAY_STATUS,
  ROUTE_DECISION,
  SETTLE_MODE,
  SOURCE_STATUS,
  STATUS_MAP_RESULT
} from './channel'
import {
  APPROVAL_STATUS,
  APPROVAL_TYPE,
  CONFIRM_LEVEL,
  ORG_TYPE,
  ROLE_CODE,
  SUBJECT_TYPE
} from './organization'
import {
  ABNORMAL_POOL_TYPE,
  ABNORMAL_STATUS,
  ACCOUNT_TYPE,
  APP_HEALTH,
  APPROVAL_BIZ,
  DEPOSIT_STATUS,
  ENTRY_MODE,
  PARENT_CATEGORY,
  PLAN_TIER,
  REPORT_TYPE,
  RISK_LEVEL,
  SCENE_CODE,
  INVOICE_STATUS,
  PAYOUT_STATUS,
  RECON_ACTION,
  RECON_DIFF_STATUS,
  RECON_DIFF_TYPE,
  SAAS_PLAN,
  SETTLEMENT_STATUS,
  SPLIT_STATUS,
  TENANT_STAGE,
  TENANT_TYPE
} from './finance'
import {
  ENV_CODE,
  EXCLUSIVE_DUTY,
  QUALIFICATION_TYPE,
  JOB_CODE,
  JOB_RUN_STATUS,
  JOB_TRIGGER,
  LOG_CATEGORY,
  LOG_RESULT,
  QRCODE_STATUS,
  QRCODE_TYPE,
  WHITELABEL_STATUS
} from './operations'

/**
 * 有序的字典注册表。
 *
 * 顺序即"下拉里先给用户看什么"，所以每类字典的条目顺序都是有意为之，
 * 不是字母序 —— 见各字典自身的注释。
 */
const DICTS = {
  channelType: CHANNEL_TYPE,
  accessMode: ACCESS_MODE,
  settleMode: SETTLE_MODE,
  channelStatus: CHANNEL_STATUS,
  enableStatus: ENABLE_STATUS,
  applyStep: APPLY_STEP,
  sourceStatus: SOURCE_STATUS,
  merchantCategory: MERCHANT_CATEGORY,
  statusMapResult: STATUS_MAP_RESULT,
  payStatus: PAY_STATUS,
  changeType: CHANGE_TYPE,
  routeDecision: ROUTE_DECISION,

  orgType: ORG_TYPE,
  subjectType: SUBJECT_TYPE,
  roleCode: ROLE_CODE,
  approvalType: APPROVAL_TYPE,
  approvalStatus: APPROVAL_STATUS,
  confirmLevel: CONFIRM_LEVEL,

  reconDiffType: RECON_DIFF_TYPE,
  abnormalPoolType: ABNORMAL_POOL_TYPE,
  abnormalStatus: ABNORMAL_STATUS,
  entryMode: ENTRY_MODE,
  riskLevel: RISK_LEVEL,
  parentCategory: PARENT_CATEGORY,
  sceneCode: SCENE_CODE,
  appHealth: APP_HEALTH,
  accountType: ACCOUNT_TYPE,
  reportType: REPORT_TYPE,
  approvalBiz: APPROVAL_BIZ,
  planTier: PLAN_TIER,
  reconDiffStatus: RECON_DIFF_STATUS,
  reconAction: RECON_ACTION,
  payoutStatus: PAYOUT_STATUS,
  settlementStatus: SETTLEMENT_STATUS,
  splitStatus: SPLIT_STATUS,
  invoiceStatus: INVOICE_STATUS,
  depositStatus: DEPOSIT_STATUS,
  saasPlan: SAAS_PLAN,
  tenantType: TENANT_TYPE,
  tenantStage: TENANT_STAGE,

  jobCode: JOB_CODE,
  exclusiveDuty: EXCLUSIVE_DUTY,
  envCode: ENV_CODE,
  qualificationType: QUALIFICATION_TYPE,
  jobRunStatus: JOB_RUN_STATUS,
  jobTrigger: JOB_TRIGGER,
  logCategory: LOG_CATEGORY,
  logResult: LOG_RESULT,
  qrcodeType: QRCODE_TYPE,
  qrcodeStatus: QRCODE_STATUS,
  whitelabelStatus: WHITELABEL_STATUS
} as const satisfies DictRegistry

/** 字典键。用 `keyof typeof DICTS` 让页面写错键名时编译期报错。 */
export type DictKind = keyof typeof DICTS

/** 全量注册表（供"字典管理"页与审计脚本遍历）。 */
export const DICT_REGISTRY = DICTS

/**
 * 统一解析入口。
 *
 * 页面上只需要记住这一个函数：`resolveDict('channelType', row.channel_type)`。
 * 它保证：空值 → `—`；未知码 → 原样 `raw: true`；**永不返回 undefined**。
 */
/**
 * 运行时覆盖层（由运营平台「数据字典」页注入）。
 *
 * 内置字典是编译期常量；用户在字典页改了标签后，**必须立刻影响全站渲染**，
 * 否则"改了但页面没变"会让运营以为没保存。
 * 这里留一个注入点而不是直接读 localStorage：
 * `packages/shared` 是纯函数层，不应知道浏览器存储——
 * 由应用层（`stores/dict-admin.ts`）在初始化时把覆盖数据塞进来。
 *
 * 键是 `kind`，值是**整类的条目数组**（整体覆盖，不逐条 merge，理由见 dict-admin.ts）。
 */
let runtimeOverrides: Readonly<Record<string, Dict>> = {}

/** 注入覆盖层。传 `{}` 即恢复内置字典。 */
export function setDictOverrides(next: Readonly<Record<string, Dict>>): void {
  runtimeOverrides = next
}

/** 某个 kind 当前生效的条目（内置 + 覆盖合并后的结果）。 */
export function effectiveDict(kind: string): Dict {
  return runtimeOverrides[kind] ?? ((DICTS as Record<string, Dict>)[kind] as Dict) ?? []
}

export function resolveDict(kind: DictKind, code: string | null | undefined): DictView {
  return resolveFromDict(effectiveDict(kind), code)
}

/** 取某类字典的可选项（下拉用），已过滤停用项。 */
export function dictOptions(kind: DictKind): ReadonlyArray<{ value: string; label: string }> {
  return optionsOf(effectiveDict(kind))
}

/** 取某类字典的全部条目（含停用，供管理页展示）。 */
export function dictEntries(kind: DictKind): Dict {
  return effectiveDict(kind)
}

/**
 * 安全渲染任意字段值。
 *
 * 用户截图里的「优先级 undefined」就是因为它：直接把字段插进模板，
 * 缺失时 Vue 会渲染成空字符串或 `undefined`。统一走这里，
 * 缺失一律显示长破折号 —— 读者能立刻区分"没有值"和"值是空的"。
 */
export function displayValue(value: unknown): string {
  if (value === null || value === undefined) return '—'
  if (typeof value === 'string') {
    const trimmed = value.trim()
    return trimmed.length === 0 ? '—' : trimmed
  }
  if (typeof value === 'number') {
    return Number.isFinite(value) ? String(value) : '—'
  }
  if (typeof value === 'boolean') return value ? '是' : '否'
  return String(value)
}

/**
 * 取"可直接显示的标签文本"。
 *
 * 详情面板（`PayDetailItem.value`）只接受字符串，没有渲染插槽，
 * 所以这类位置需要一个"给我中文"的函数，而不是 `DictView`。
 *
 * `kind` 可以是状态机 kind（payment/settlement/…），
 * 也可以是业务字典 kind（channelType/enableStatus/…），两者都能解析 ——
 * 调用方不用记"这个字段属于哪套字典"，把列名/字段名对应的 kind 传进来即可。
 */
export function statusLabel(kind: StatusKind | DictKind, code: string | null | undefined): string {
  if (kind in DICTS) return resolveDict(kind as DictKind, code).label
  return resolveStatus(kind as StatusKind, code).label
}

export type { Dict, DictEntry, DictTone, DictView }

export * from './channel-scene'
