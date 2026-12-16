/**
 * 字典的可编辑覆盖层（运营平台「数据字典」页写入）。
 *
 * ## 为什么需要它 —— 以及它不能做什么
 *
 * 用户要求「数据字典也能添加类型和类型下的东西」。但内置字典是
 * `packages/shared` 里的**编译期常量**，后端又是冻结面（不能加字典接口），
 * 所以唯一可行的落地方式是：**在同一份内置字典之上叠一层可写覆盖**。
 *
 *   localStorage 覆写  >  内置常量
 *
 * ## 诚实声明（UI 上也要写出来）
 *
 * 这层覆写只对**当前浏览器**生效。它是演示/临时调整通道，不是正式配置中心。
 * 页面顶部必须明示「当前为本地演示数据，正式环境由后端字典服务提供」——
 * 否则运营会以为改了字典全平台生效。这句话在上线前不能删。
 *
 * ## 覆盖粒度
 *
 * 按「字典类型」整体覆盖（而不是逐条 merge）。
 * 理由：运营在页面上看到的是一个类型下的完整条目列表，逐条 merge 会让
 * "为什么我删了一条但页面上还有"变得无法解释 —— 列表必须所见即所得。
 *
 * ## 存储格式
 *
 * ```json
 * {
 *   "channelType": { "label": "渠道类型", "entries": [{ "code": "WXPAY", ... }] },
 *   "custom:receiptScene": { "label": "收款场景", "entries": [...] }
 * }
 * ```
 * 自定义类型的键带 `custom:` 前缀，与内置 kind 分开命名空间，
 * 避免与将来新增的内置字典撞名。
 */

import { ref, shallowRef } from 'vue'
import { DICT_REGISTRY, setDictOverrides, type Dict } from '@pos-web/shared'

/** 一条可编辑的字典条目（与 shared 的 DictEntry 同形，去掉 readonly）。 */
export interface EditableDictEntry {
  code: string
  label: string
  tone: 'success' | 'processing' | 'warning' | 'error' | 'default'
  remark?: string
  enabled?: boolean
}

/** 一个可编辑的字典类型。 */
export interface EditableDictType {
  /** 内置 kind（如 `channelType`），或自定义类型键 `custom:xxx`。 */
  kind: string
  /** 中文名称（如「渠道类型」）。 */
  label: string
  /** 类型编码（如 `channel_type`），只用于展示与导出。 */
  code: string
  /** 是否自定义（用户新增的，内置字典里没有）。 */
  custom: boolean
  /** 类型级状态（停用后不会出现在下拉选项里，但历史值仍能解析；缺省视为启用）。 */
  enabled?: boolean
  /** 备注说明。 */
  remark?: string
  /** 创建时间（本地演示数据记录，格式 YYYY-MM-DD HH:mm:ss）。 */
  createdAt?: string
  entries: EditableDictEntry[]
}

const STORAGE_KEY = 'pay-console:dict-overrides:v1'

/**
 * 覆写版本戳（跨标签同步，P1）。
 *
 * 浏览器原生 `storage` 事件只在**其它**标签页触发，本页写 localStorage 不会回调自己，
 * 因此不会自激循环。版本戳的作用是把「覆写变了」这件事表达成一个独立的、单调递增的键：
 *   - 即使覆写内容恰好相同（例如恢复内置后又改回原样），版本号仍会变，其它标签页仍会刷新；
 *   - 接收方只读不写，重放 `initDictOverrides()` 即可，绝不 bump 版本 —— 这是防环的关键。
 */
const VERSION_KEY = 'pay-console:dict-overrides:v1:version'

/** 内置字典的中文名（`DICT_REGISTRY` 只有 kind，没有显示名）。 */
const BUILTIN_LABELS: Readonly<Record<string, string>> = {
  channelType: '渠道类型',
  accessMode: '接入模式',
  settleMode: '结算方式',
  channelStatus: '渠道状态',
  sourceStatus: '号源状态',
  merchantCategory: '商户类目',
  parentCategory: '父类目',
  statusMapResult: '状态映射结果',
  routeDecision: '路由决策',
  applyStep: '进件步骤',
  enableStatus: '启停状态',
  entryMode: '进件入口',
  riskLevel: '风险等级',
  sceneCode: '支付场景',
  appHealth: '应用健康度',
  accountType: '账户类型',
  reportType: '报送类型',
  approvalBiz: '审批业务类型',
  planTier: '套餐档位',
  reconDiffType: '对账差异类型',
  reconDiffStatus: '对账差异状态',
  reconAction: '差异处置动作',
  payoutStatus: '划付状态',
  settlementStatus: '结算状态',
  splitStatus: '分账状态',
  invoiceStatus: '发票状态',
  depositStatus: '保证金状态',
  saasPlan: '租户套餐',
  tenantType: '租户类型',
  tenantStage: '租户生命周期',
  abnormalPoolType: '异常池类型',
  abnormalStatus: '异常池状态',
  jobCode: '任务编码',
  exclusiveDuty: '唯一职责',
  envCode: '运行环境',
  qualificationType: '资质类型',
  jobRunStatus: '任务运行状态',
  jobTrigger: '任务触发方式',
  logCategory: '日志类别',
  logResult: '日志结果',
  orgType: '组织类型',
  subjectType: '主体类型',
  roleCode: '角色编码',
  approvalType: '审批类型',
  approvalStatus: '审批状态',
  confirmLevel: '确认级别'
}

/** 类型编码（下划线形式）由 kind 推导，供页面展示「类型编码」。 */
function toTypeCode(kind: string): string {
  return kind
    .replace(/^custom:/, '')
    .replace(/([a-z0-9])([A-Z])/g, '$1_$2')
    .toLowerCase()
}

/** 把内置字典转成可编辑形态。 */
function builtinAsEditable(): EditableDictType[] {
  return Object.entries(DICT_REGISTRY).map(([kind, dict]) => ({
    kind,
    label: BUILTIN_LABELS[kind] ?? kind,
    code: toTypeCode(kind),
    custom: false,
    entries: (dict as readonly { code: string; label: string; tone: string; remark?: string; enabled?: boolean }[]).map(
      (item) => ({
        code: item.code,
        label: item.label,
        tone: item.tone as EditableDictEntry['tone'],
        remark: item.remark,
        enabled: item.enabled
      })
    )
  }))
}

/** 读取 localStorage 里的覆盖（解析失败就丢弃，不让坏数据卡住页面）。 */
function readOverrides(): Record<string, EditableDictType> {
  try {
    const raw = localStorage.getItem(STORAGE_KEY)
    if (!raw) return {}
    const parsed = JSON.parse(raw) as Record<string, EditableDictType>
    if (!parsed || typeof parsed !== 'object') return {}
    // 过滤掉结构不对的键，避免一个坏条目拖垮整页
    const out: Record<string, EditableDictType> = {}
    for (const [key, value] of Object.entries(parsed)) {
      if (value && Array.isArray(value.entries)) out[key] = { ...value, kind: key }
    }
    return out
  } catch {
    return {}
  }
}

/** 覆盖层（响应式）。页面读它、写它，内置字典作为只读基线。 */
const overrides = ref<Record<string, EditableDictType>>(readOverrides())

/** 全部类型（内置 + 自定义），已套用覆盖。 */
export const dictTypes = shallowRef<EditableDictType[]>(buildTypes())

function buildTypes(): EditableDictType[] {
  const builtin = builtinAsEditable()
  const map = new Map(builtin.map((t) => [t.kind, { ...t, entries: [...t.entries] }]))
  for (const [kind, value] of Object.entries(overrides.value)) {
    if (map.has(kind)) {
      map.set(kind, { ...map.get(kind)!, ...value, kind, custom: false, entries: [...value.entries] })
    } else {
      map.set(kind, { ...value, kind, custom: true })
    }
  }
  return [...map.values()]
}

/**
 * 把当前覆盖推给 `@pos-web/shared`，让全站 `resolveDict` 立刻生效。
 *
 * 这是「改了字典 → 页面马上变」的关键一步：没有它，页面会继续用内置常量渲染，
 * 运营会以为"保存没成功"。
 */
function syncToShared(): void {
  const out: Record<string, Dict> = {}
  for (const [kind, value] of Object.entries(overrides.value)) {
    out[kind] = value.entries.map((e) => ({
      code: e.code,
      label: e.label,
      tone: e.tone,
      remark: e.remark,
      enabled: e.enabled
    }))
  }
  setDictOverrides(out)
}

/** 覆写发生写入时自增版本戳；读路径绝不调用它。 */
function bumpVersion(): void {
  try {
    const current = Number(localStorage.getItem(VERSION_KEY))
    localStorage.setItem(VERSION_KEY, String(Number.isFinite(current) ? current + 1 : 1))
  } catch {
    /* 存储被禁用时静默失败：本次会话内改动仍生效 */
  }
}

function persist(): void {
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(overrides.value))
  } catch {
    /* 存储写满/被禁用时静默失败：本次会话内改动仍生效，刷新会丢 —— 已在页面提示 */
  }
  // 必须先 bump 再推送内存态，其它标签页收到事件后会来重新读取最新的 STORAGE_KEY。
  bumpVersion()
  syncToShared()
  dictTypes.value = buildTypes()
}

/**
 * 从 localStorage 重新读取并应用（**只读路径**：不写任何 key、不 bump 版本）。
 *
 * `syncToShared` 会更新 shared 注入点，`dictTypes.value` 换一个新数组引用，
 * 于是所有正在用 `dictTypes` 的页面（含 DictsView）都会自动重新渲染。
 */
function applyFromStorage(): void {
  overrides.value = readOverrides()
  syncToShared()
  dictTypes.value = buildTypes()
}

let storageSyncInstalled = false

/**
 * 安装跨标签同步监听（幂等，可安全重复调用）。
 *
 * 只监听覆写键与版本戳；收到事件就重新读取。回调内不含任何 localStorage 写入，
 * 加上浏览器本来就不会把 storage 事件派发给写入方，因此不存在无限循环。
 */
export function installDictStorageSync(): void {
  if (storageSyncInstalled || typeof window === 'undefined') return
  storageSyncInstalled = true
  window.addEventListener('storage', (event: StorageEvent) => {
    if (event.key !== STORAGE_KEY && event.key !== VERSION_KEY) return
    applyFromStorage()
  })
}

/**
 * 把已保存的覆盖灌进 shared，并安装跨标签同步。
 *
 * 每次调用都从 localStorage 重新读取，因此既可用于启动初始化（main.ts），
 * 也可作为其它标签页变更后的刷新入口 —— 两者是同一条只读路径，不会回写存储。
 */
export function initDictOverrides(): void {
  installDictStorageSync()
  applyFromStorage()
}

/** 供页面主动触发的一次性刷新（语义同 initDictOverrides，只读取、不回写）。 */
export function refreshDictOverrides(): void {
  initDictOverrides()
}

/** 保存一个类型（新增或编辑）。 */
export function saveDictType(next: EditableDictType): void {
  overrides.value = {
    ...overrides.value,
    [next.kind]: { ...next, custom: next.custom || !(next.kind in DICT_REGISTRY) }
  }
  persist()
}

/** 删除一个**自定义**类型（内置类型不允许删，只能停用条目）。 */
export function removeDictType(kind: string): void {
  if (kind in DICT_REGISTRY) return
  const next = { ...overrides.value }
  delete next[kind]
  overrides.value = next
  persist()
}

/** 重置为内置字典（清空全部覆盖）。 */
export function resetOverrides(): void {
  overrides.value = {}
  try {
    localStorage.removeItem(STORAGE_KEY)
  } catch {
    /* ignore */
  }
  bumpVersion()
  syncToShared()
  dictTypes.value = buildTypes()
}

/** 某类型下可直接给下拉用的选项。 */
export function optionsOfType(type: EditableDictType): EditableDictEntry[] {
  return type.entries.filter((e) => e.enabled !== false)
}

/** 导出为 CSV（类型 + 条目，一类多行）。 */
export function exportCsv(types: readonly EditableDictType[]): string {
  const rows: string[] = ['类型编码,类型名称,数据标签,数据键值,颜色类型,排序,状态,备注']
  for (const t of types) {
    t.entries.forEach((e, index) => {
      const cells = [
        t.code,
        t.label,
        e.label,
        e.code,
        e.tone,
        String(index + 1),
        e.enabled === false ? '停用' : '启用',
        e.remark ?? ''
      ]
      // 逗号/引号需要转义，否则 Excel 打开会串列
      rows.push(cells.map((c) => (/[",\n]/.test(c) ? `"${c.replace(/"/g, '""')}"` : c)).join(','))
    })
  }
  return rows.join('\n')
}
