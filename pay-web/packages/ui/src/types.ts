/** 列表页五态（F10 §4、F11 §6.3）：加载、空、错、无权限、只读。 */
export type PayPageStateValue = 'loading' | 'empty' | 'error' | 'forbidden' | 'readonly'

/** 列表列定义；页面只声明语义列，不直接依赖组件库类型。 */
export interface PayTableColumn {
  readonly key: string
  readonly title: string
  readonly dataIndex?: string
  readonly width?: number
  readonly align?: 'left' | 'center' | 'right'
  /** 列优先级（规范 §8.2 表格降列规则）：1=主键（永不隐藏）2=常用 3=参考。<768px 时 2/3 进卡片体。 */
  readonly priority?: 1 | 2 | 3
  /**
   * 允许行内编辑（规范 §6.3 只允许三类）：
   * `switch` 启用/停用、`select` 单枚举、`text` 备注/别名。
   * 金额、费率、限额类字段**禁止**设此字段。
   */
  readonly inlineEdit?: 'switch' | 'select' | 'text'
  /** 该列值可点击下钻；返回目标路径，'#' 表示由页面自己处理。 */
  readonly linkTo?: (row: unknown) => string
}

/** 详情面板条目；值由页面格式化后传入。 */
export interface PayDetailItem {
  readonly label: string
  readonly value: string
}

/** 页签条目；count 只在有意义时给（待处理数等），不给就不渲染徽标。 */
export interface PayTabItem {
  readonly key: string
  readonly label: string
  readonly count?: number
}

/** 指标条条目；值已由页面格式化，组件不做换算。 */
export interface PayStatItem {
  readonly label: string
  readonly value: string
  readonly unit?: string
  readonly delta?: string
  readonly tone?: 'up' | 'down' | 'warn' | 'neutral'
  readonly hint?: string
}

/** 工作台指标卡；只展示服务端下发值，不在组件内计算。 */
export interface WorkbenchCard {
  readonly label: string
  readonly value: string
  readonly description?: string
}

/** 环形图分段；value 由页面聚合后传入，组件只做比例换算。 */
export interface PayRingSegment {
  readonly label: string
  readonly value: number
  readonly tone?: 'up' | 'down' | 'warn' | 'neutral'
}

/** 条形图条目；max 不传时按同组最大值归一。 */
export interface PayBarItem {
  readonly label: string
  readonly value: number
  readonly max?: number
  readonly tone?: 'up' | 'down' | 'warn' | 'neutral'
  readonly hint?: string
}

/**
 * 折线/面积图条目。
 * `value` 只决定高度；`display` 是服务端已格式化的展示串（不在前端换算）。
 */
export interface PayLinePoint {
  readonly label: string
  readonly value: number
  readonly display?: string
}

/** 时间线条目；时间与文案由页面格式化。 */
export interface PayTimelineEvent {
  readonly time: string
  readonly title: string
  readonly detail?: string
  readonly tone?: 'up' | 'down' | 'warn' | 'neutral'
}

/** 首屏大数字磁贴条目。 */
export interface PayHeroItem {
  readonly label: string
  readonly value: string
  readonly unit?: string
  readonly hint?: string
  readonly tone?: 'up' | 'down' | 'warn' | 'neutral'
}

/** 导出任务条目；状态文案由页面用状态字典解析后传入。 */
export interface PayExportTaskItem {
  readonly exportNo: string
  readonly exportType: string
  readonly status: string
  readonly statusLabel: string
  readonly rowCount: number | null
  readonly createdAt: string
  readonly canDownload: boolean
  readonly note?: string
}

/** 登录表单值；字段名与 `/v1/auth/login` 的 snake_case 契约保持一致。 */
export interface LoginFormValues {
  readonly tenant_code: string
  readonly account: string
  readonly password: string
  /** §3.11.5：平台岗强制 TOTP，开启 MFA 的账号必须携带 6 位动态码。 */
  readonly mfa_code?: string
}
