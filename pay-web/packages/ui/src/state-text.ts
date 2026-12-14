import type { PayPageStateValue } from './types'

/**
 * 五态文案由组件统一提供，避免每页硬编码（F10 §4）。
 *
 * `empty` 只是**没有场景信息时的兜底标题**，不承载"为什么空"。
 * 真正的空态文案必须走 `emptyStateText(scene)`：需求 §18.2 第 5 条要求
 * "列表为空时给出为什么空，不能只显示'暂无数据'"。
 * 这里刻意不再保留"暂无数据"——它是全站被复制最多、信息量为零的一句话。
 */
export const PAY_PAGE_STATE_TEXT: Readonly<Record<PayPageStateValue, string>> = {
  loading: '加载中',
  empty: '当前条件下没有记录',
  error: '加载失败，请重试',
  forbidden: '无访问权限',
  readonly: '只读浏览'
}

/**
 * 空态五类场景（主理人裁决书 EN-2 指定）。
 *
 * 这五类覆盖了"为什么空"的全部业务成因，页面只需选一个场景，
 * 不得自造第六类，也不得跳过场景直接写字符串——否则空态会退化成"暂无数据"。
 */
export type EmptyScene = 'noPermission' | 'noData' | 'filtered' | 'notOpened' | 'firstUse'

export interface EmptyStateText {
  readonly title: string
  readonly description: string
}

/**
 * 按场景取空态文案（标题 + 说明）。
 *
 * 每个 `description` 都必须同时回答两件事：**为什么空** 与 **怎么才会有**。
 * 少任一件，用户就只能在"没有数据"和"是不是坏了"之间猜。
 *
 * @param scene 空态成因，五选一
 * @param context.filterHint 仅 `filtered` 场景使用：当前生效的筛选条件摘要，
 *        由页面传入（如"时间 2026-12-01 至 2026-12-08、状态=成功"）。
 *        不传时给通用说明，仍满足"说清原因"。
 */
export function emptyStateText(
  scene: EmptyScene,
  context?: { readonly filterHint?: string }
): EmptyStateText {
  switch (scene) {
    case 'noPermission':
      return {
        title: '没有查看该数据的权限',
        description:
          '当前账号未被授予这部分数据的查看权限，因此这里不会显示任何记录。这不是数据为空。如需查看，请联系管理员为你开通对应权限。'
      }
    case 'filtered': {
      const hint = context?.filterHint?.trim()
      const reason = hint
        ? `当前生效的筛选条件是：${hint}。这些条件把结果全部排除了。`
        : '当前筛选条件过窄，把结果全部排除了。'
      return {
        title: '没有符合筛选条件的记录',
        description: `${reason}数据本身是有的，可以减少筛选条件或放宽时间范围后重新查询。`
      }
    }
    case 'notOpened':
      return {
        title: '该项功能尚未开通',
        description:
          '当前租户或套餐未包含这项功能，所以没有可显示的数据。功能开通后会立即出现在这里，期间产生的存量数据不会回收，也不需要补录。'
      }
    case 'firstUse':
      return {
        title: '还没有产生任何数据',
        description:
          '这是首次使用该功能，业务上还没有数据产生。完成对应的业务操作后，记录会自动出现在这里，不需要手动创建。'
      }
    case 'noData':
    default:
      return {
        title: '当前条件下没有记录',
        description:
          '查询已正常完成，按当前条件确实没有匹配到数据。可以调整筛选条件或放宽时间范围后重新查询；若近期应有数据，请核对时间范围是否选对了。'
      }
  }
}

/**
 * 空态说明的默认值（`noData` 场景）。
 *
 * 单独导出是因为 `withDefaults(defineProps(...))` 的默认值在 `<script setup>` 里
 * **不能引用本地声明的变量**（编译期会提升到 setup 外）；引用模块作用域的导入常量则可以。
 */
export const PAY_EMPTY_DEFAULT_DESCRIPTION: string = emptyStateText('noData').description

/**
 * 两类容器的默认空态场景。
 *
 * - **页面级**（`PayPageState` 独立出现）：默认 `noData`。整页为空时成因未知，
 *   只能说"按当前条件没有数据"，不能替用户断言是筛选造成的。
 * - **列表级**（`PayDataTable` 内嵌）：默认 `filtered`。列表页绝大多数空态是
 *   "筛选把结果排除了"——用户刚点过查询，最需要知道的是"条件太窄"而不是"没数据"。
 *
 * 页面若知道更精确的成因（如"今日无交易""尚未开通"），应传自己的 `title`/`description`
 * 或 `emptyScene` 覆盖，不要依赖这里的默认值。
 */
export const PAY_EMPTY_SCENE_DEFAULT_PAGE: EmptyScene = 'noData'
export const PAY_EMPTY_SCENE_DEFAULT_LIST: EmptyScene = 'filtered'

/**
 * 空态场景模板（docs/ux/五态与文案规范-20261208.md §2.3）。
 *
 * 铁律：空态标题永远不能只写"暂无数据"，必须说清"为什么空"。
 * 页面按场景取用，禁止自造；同页多场景命中时按 `PAY_EMPTY_SCENARIO_ORDER` 取第一个。
 * `{}` 为必替换变量，不替换视为未完成（模板保留花括号以便 QA 一眼发现漏填）。
 */
export const PAY_EMPTY_SCENARIO_TEXT = {
  /** E-01 有权限有全量数据，但当前筛选条件太窄。 */
  'E-01': '没有符合筛选条件的记录',
  /** E-02 默认时间窗内确实为 0。 */
  'E-02': '今日暂无交易',
  /** E-03 主体创建后从未产生过该对象。 */
  'E-03': '还没有{对象}',
  /** E-04 待办为空的正向空态（此态不给动作）。 */
  'E-04': '没有待处理事项',
  /** E-05 服务商/上级主体名下尚无子对象。 */
  'E-05': '名下还没有商户',
  /** E-06 单号/手机号等精确查询无命中。 */
  'E-06': '没有查到这个单号',
  /** E-07 有页面权限但数据域内无对象。 */
  'E-07': '你的数据范围内没有记录',
  /** E-08 `ready:false` 或能力位未开通（08 §8.4）。 */
  'E-08': '当前套餐不含「{能力}」',
  /** E-09 跨度 > 92 天或深分页 > 10000 条（需求 §3.12.1）。 */
  'E-09': '当前范围超出可查上限',
  /** E-10 周期性任务未到点（对账 T+1、账单月初）。 */
  'E-10': '本期{对象}尚未生成',
  /** E-11 必填筛选未填（如平台跨租户查询未给 tenant_id）——不是加载失败。 */
  'E-11': '请先选择{对象}',
  /** E-12 数据按留存策略已归档。 */
  'E-12': '该时段数据已归档'
} as const

export type PayEmptyScenario = keyof typeof PAY_EMPTY_SCENARIO_TEXT

/**
 * 空态场景优先级：同页多个场景同时命中时取最先命中者。
 *
 * 顺序理由：先排除"根本没查"（E-11）与"没开通"（E-08），
 * 再区分"没权限范围"（E-07）与"真没数据"（E-02/E-03），
 * 最后才归因到筛选（E-01）——否则筛选条件会掩盖前四类真实原因。
 */
export const PAY_EMPTY_SCENARIO_ORDER: readonly PayEmptyScenario[] = [
  'E-11',
  'E-08',
  'E-07',
  'E-09',
  'E-06',
  'E-02',
  'E-03',
  'E-05',
  'E-10',
  'E-12',
  'E-01',
  'E-04'
] as const

/**
 * 错误态必填项（docs/ux/五态与文案规范-20261208.md §3.1/§3.4）。
 *
 * 错误态缺 `request_id` 等于让用户无法报障：客服拿不到 trace 只能让用户复述现场。
 * 平台角色可额外展示错误码与 trace_id；商户/服务商角色不得展示（08 §8.5）。
 */
export const PAY_ERROR_HINT = {
  /** request_id 缺失时的兜底文案（网络层失败拿不到）。 */
  missingRequestId: 'request_id：未获取到（网络层失败）'
} as const

/** 拼接一条完整排查信息；缺 request_id 时给可读兜底，不隐藏该行。 */
export function formatRequestIdHint(requestId: string | undefined): string {
  return requestId ? `request_id：${requestId}` : PAY_ERROR_HINT.missingRequestId
}

/** 错误态标题（§3.3 九类），页面按失败类型取用。 */
export const PAY_ERROR_KIND_TEXT = {
  ER_01: '网络连接已断开',
  ER_02: '请求超时',
  ER_03: '服务暂时不可用',
  ER_04: '{业务原因}',
  ER_05: '你的权限已变更',
  ER_06: '该记录已被他人修改',
  ER_07: '该操作已提交',
  ER_08: '{n} 项处理失败，{m} 项成功',
  ER_09: '返回数据不完整'
} as const

/**
 * 未知态固定文案（§5，业务层 G2）。
 *
 * 未知不是失败也不是成功，对外唯一合法措辞是"处理中"。
 * 判失败会让收银员让顾客重付（双付），判成功会让平台短款——两者都是资损。
 */
export const PAY_UNKNOWN_TEXT = {
  /** 列表状态列 / 详情状态区。 */
  label: '处理中',
  /** 详情页副说明。 */
  detail: '正在向{渠道}确认结果，通常 30 秒内完成',
  /** 收银台（消费者侧）。 */
  cashierConsumer: '支付处理中，请稍候',
  /** 收银台（收银员侧）。 */
  cashierOperator: '支付处理中，请稍候。正在查单（第 {n} 次），请勿让顾客重复扫码',
  /** 已转异常池。 */
  abnormalPool: '已转异常池',
  /** 满 24 小时自动落态。 */
  autoIgnored: '已忽略（超时未处置自动忽略）',
  /** 查单梯度耗尽转人工。 */
  toManual: '已转人工核实'
} as const

/**
 * 无权限态文案（§4.1）。
 *
 * 只用于两种情况：地址栏直敲 URL / 会话中权限被撤销。
 * 正常导航路径下入口就不该出现（H4：权限只做减法）。
 */
export const PAY_FORBIDDEN_TEXT = {
  title: '没有访问该页面的权限',
  description: '当前账号缺少「{权限名}」权限。如需访问，请联系{对接角色}为你开通。',
  backHome: '返回首页',
  submitTicket: '提交工单'
} as const

/**
 * 只读原因枚举（§4.2）。
 *
 * 只读是主体态、不是权限缺失：数据照常可查可导出，写操作不出现（不是禁用）。
 */
export const PAY_READONLY_REASON_TEXT = {
  noWritePermission: '当前会话无写权限',
  subjectStopped: '主体已停用，仅可查看',
  approverReadonly: '审批人不可编辑',
  archived: '数据已归档'
} as const

export type PayReadonlyReason = keyof typeof PAY_READONLY_REASON_TEXT

/**
 * 状态文案禁用词（docs/ux/五态与文案规范-20261208.md §5.5）。
 *
 * 用于单测 grep 断言与 QA 抽查。注意两类词的适用范围不同：
 *
 * - `PAY_NAMING_VIOLATION_WORDS`：**全站任何用户可见文本**均不得出现。
 * - `PAY_UNKNOWN_VIOLATION_WORDS`：仅适用于**未知态（UNKNOWN）的渲染上下文**。
 *   `失败` 本身是合法状态（渠道明确返回失败时必须显示"支付失败"），
 *   它只禁止被用来描述未知态——因为未知既不是成功也不是失败（业务层 G2）。
 *
 * 因此不要用一个数组包打天下：拿 `失败` 去全站 grep 会误报几十处合法文案。
 */
export const PAY_NAMING_VIOLATION_WORDS: readonly string[] = [
  '提现',
  '账户余额',
  '钱包',
  '充值'
] as const

/**
 * 未知态渲染上下文的禁用词（§5.5）。
 *
 * 判定方式：先定位所有 `state === 'UNKNOWN'` / `resolveStatus` 返回 `tone: 'default'`
 * 且码值含 UNKNOWN 的渲染分支，再断言该分支产出的文本不含这些词。
 * 例外：`异常池` 是业务实体名，合法；`异常` 单独作订单状态非法。
 */
export const PAY_UNKNOWN_VIOLATION_WORDS: readonly string[] = [
  '失败',
  '未知',
  '超时失败',
  '未确认是否成功',
  '挂起'
] as const

/** 「提交成功」类含糊文案（08 §8.3 禁止：必须落到已提交/待审批/已生效三态之一）。 */
export const PAY_SUBMIT_VIOLATION_WORDS: readonly string[] = ['提交成功', '操作成功'] as const
