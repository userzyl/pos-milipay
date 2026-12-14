/** 列表页五态（F10 §4、F11 §6.3）：加载、空、错、无权限、只读。 */
export type PayPageStateValue = 'loading' | 'empty' | 'error' | 'forbidden' | 'readonly'

/** 列表列定义；页面只声明语义列，不直接依赖组件库类型。 */
export interface PayTableColumn {
  readonly key: string
  readonly title: string
  readonly dataIndex?: string
  readonly width?: number
  readonly align?: 'left' | 'center' | 'right'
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
