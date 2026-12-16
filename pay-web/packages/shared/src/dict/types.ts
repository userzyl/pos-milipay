/**
 * 统一数据字典的条目结构与注册表基座。
 *
 * ## 为什么要有这个文件（而不是继续在 `status.ts` 里堆常量）
 *
 * 用户提的问题是"状态、类型、下拉全都在展示英文枚举"。根因不是缺几个映射，
 * 而是**没有"业务枚举"这个概念**：各页面各自拼字符串、各自决定兜底，
 * 结果是 `ENABLED` / `R_PLATFORM_ADMIN` / `UNIQUE_FUND_DUTY` 到处直出。
 *
 * 这里把它收敛成一件事：**任何面向用户的业务代码，都必须经过字典解析**。
 *
 * ## 与 `status.ts` 的分工
 *
 * - `status.ts`：只管**状态机里的状态**（36 类，带色调语义，与流转强相关）。
 * - 本目录：管**非状态的业务枚举**——渠道类型、接入模式、结算方式、
 *   差异类型、角色码、任务码、租户类型等。
 *
 * 两者共用同一套 `DictEntry` 与 `tone` 词汇，页面上不需要记住"这个该用哪个函数"：
 * 统一走 `resolveDict(kind, code)`。
 *
 * ## 为什么条目是对象而不是 `'ENABLED': '启用'` 这样的简单映射
 *
 * 需求要求后续"运营平台可编辑字典"。可编辑意味着每一条都要能独立开关、
 * 能写备注说明"这个码什么时候用"、能标记是否对用户可见。
 * 现在就把结构留出来，UI 层以后直接读写同一份数据，不用再改数据模型。
 */

/** 与 `status.ts` 的 `StatusTone` 保持一致，避免两套色调词汇。 */
export type DictTone = 'success' | 'processing' | 'warning' | 'error' | 'default'

export interface DictEntry {
  /** 原始代码（与后端/接口返回的一致，不改）。 */
  readonly code: string
  /** 面向用户的中文名。 */
  readonly label: string
  /** 语义色调；纯名词类的字典一律 `default`。 */
  readonly tone: DictTone
  /** 这个码什么时候用、与相邻码的区别。给人看的说明，也会进 tooltip。 */
  readonly remark?: string
  /**
   * 是否启用。停用的条目**仍然可以解析出 label**（历史数据要能显示），
   * 但不应出现在新建表单的下拉里 —— 这就是"可编辑字典"的基础：停用而不删除，
   * 保证旧记录仍可解释。
   */
  readonly enabled?: boolean
}

/** 一个字典 = 一个有序条目数组（顺序即下拉展示顺序）。 */
export type Dict = readonly DictEntry[]

/** 注册表：kind → 条目数组。 */
export type DictRegistry = Readonly<Record<string, Dict>>

/** 解析结果：永远有 `label`，未知码不返回 `undefined`。 */
export interface DictView {
  readonly code: string
  readonly label: string
  readonly tone: DictTone
  /** true 表示字典里没有这个码，`label` 就是原始码（页面据此显示"原始码"样式）。 */
  readonly raw: boolean
  /** 备注（有则给 tooltip 用）。 */
  readonly remark?: string
}

/** 助手：定义一个条目，自动补 `enabled: true`，减少重复。 */
export function entry(
  code: string,
  label: string,
  tone: DictTone = 'default',
  remark?: string
): DictEntry {
  return { code, label, tone, remark, enabled: true }
}

/**
 * 解析一个业务代码。
 *
 * **绝不返回 `undefined`**（用户截图里的 `优先级 undefined` 就是这类问题）：
 * - 空值 → `—`（长破折号），表示"没有这个字段"，而不是"没有映射"
 * - 未知码 → 原样返回，`raw: true`，让页面能显式标注"原始码"
 */
export function resolveFromDict(dict: Dict | undefined, code: string | null | undefined): DictView {
  const value = typeof code === 'string' ? code.trim() : ''
  if (!value) {
    return { code: '', label: '—', tone: 'default', raw: false }
  }
  const found = dict?.find((item) => item.code === value)
  if (!found) {
    return { code: value, label: value, tone: 'default', raw: true }
  }
  return {
    code: found.code,
    label: found.label,
    tone: found.tone,
    raw: false,
    remark: found.remark
  }
}

/**
 * 取某个字典里"可选项"（用于下拉）。
 * 只返回 `enabled !== false` 的条目 —— 停用码仍能解析显示，但不该再被选中。
 */
export function optionsOf(dict: Dict | undefined): ReadonlyArray<{ value: string; label: string }> {
  return (dict ?? [])
    .filter((item) => item.enabled !== false)
    .map((item) => ({ value: item.code, label: item.label }))
}
