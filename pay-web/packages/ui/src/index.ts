/**
 * @pos-web/ui 唯一出口。
 *
 * 约束：组件只通过 props 接收数据与权限判定器，不 import request、不调用接口。
 * 五态是列表页的统一口径（F10 §4、F11 §6.3），页面不得各写一套空态/错态。
 */

export {
  PAY_EMPTY_DEFAULT_DESCRIPTION,
  PAY_EMPTY_SCENE_DEFAULT_LIST,
  PAY_EMPTY_SCENE_DEFAULT_PAGE,
  PAY_EMPTY_SCENARIO_ORDER,
  PAY_EMPTY_SCENARIO_TEXT,
  PAY_ERROR_HINT,
  PAY_ERROR_KIND_TEXT,
  PAY_FORBIDDEN_TEXT,
  PAY_NAMING_VIOLATION_WORDS,
  PAY_PAGE_STATE_TEXT,
  PAY_READONLY_REASON_TEXT,
  PAY_SUBMIT_VIOLATION_WORDS,
  PAY_UNKNOWN_TEXT,
  PAY_UNKNOWN_VIOLATION_WORDS,
  emptyStateText,
  formatRequestIdHint
} from './state-text'
export type { EmptyScene, EmptyStateText, PayEmptyScenario, PayReadonlyReason } from './state-text'
export type {
  LoginFormValues,
  PayBarItem,
  PayDetailItem,
  PayExportTaskItem,
  PayHeroItem,
  PayLinePoint,
  PayPageStateValue,
  PayRingSegment,
  PayStatItem,
  PayTabItem,
  PayTableColumn,
  PayTimelineEvent,
  WorkbenchCard
} from './types'

/* 主题：浅色 / 深色 / 跟随系统（视觉系统 §2.4）。纯视觉能力，不含业务状态。 */
export {
  DEFAULT_THEME_PREFERENCE,
  THEME_GLYPH,
  THEME_LABEL,
  THEME_STORAGE_KEY,
  applyTheme,
  initTheme,
  nextPreference,
  prefersDark,
  readThemePreference,
  resolveTheme,
  setThemePreference,
  watchSystemTheme
} from './theme'
export type { ResolvedTheme, ThemePreference } from './theme'

/* Ant Design v6 主题桥：把 CSS 令牌映射成组件库 ThemeConfig，供 App.vue 注入。 */
export { END_BRAND_COLOR, buildAntdTheme, useResolvedTheme } from './antd-theme'
export type { ConsoleEnd } from './antd-theme'

export { default as GlassCard } from './components/GlassCard.vue'
export { default as PageHeader } from './components/PageHeader.vue'
export { default as PayAmount } from './components/PayAmount.vue'
export { default as PayBars } from './components/PayBars.vue'
export { default as PayDataTable } from './components/PayDataTable.vue'
export { default as PayDetailPanel } from './components/PayDetailPanel.vue'
export { default as PayDrawer } from './components/PayDrawer.vue'
/** 语义别名：同一组件，新代码用 PayModal；PayDrawer 保留以兼容既有调用。 */
export { default as PayModal } from './components/PayDrawer.vue'
export { default as PayEmptyArt } from './components/PayEmptyArt.vue'
export { default as PayExportTask } from './components/PayExportTask.vue'
export { default as PayHero } from './components/PayHero.vue'
export { default as PayPageState } from './components/PayPageState.vue'
export { default as PayFlowDoc } from './components/PayFlowDoc.vue'
export type { FlowDoc, FlowStepDoc } from './components/PayFlowDoc.vue'
export { default as PayLineChart } from './components/PayLineChart.vue'
export { default as PayQueryForm } from './components/PayQueryForm.vue'
export { default as PayRing } from './components/PayRing.vue'
export { default as PayStatStrip } from './components/PayStatStrip.vue'
export { default as PayStatusTag } from './components/PayStatusTag.vue'
export { default as DictText } from './components/DictText.vue'
export { default as PayTabs } from './components/PayTabs.vue'
export { default as PayTimeline } from './components/PayTimeline.vue'

export { default as ConsoleLayout } from './layouts/ConsoleLayout.vue'
export type { CommandResult } from './layouts/ConsoleLayout.vue'
export { default as ForbiddenView } from './pages/ForbiddenView.vue'
export { default as LoginView } from './pages/LoginView.vue'
export { default as ForgotPasswordDialog } from './pages/ForgotPasswordDialog.vue'
export { default as NotFoundView } from './pages/NotFoundView.vue'
export { default as WorkbenchView } from './pages/WorkbenchView.vue'

/* V7 页面套件（标准 CRUD 范式骨架，规范 §6）。 */
export * from './patterns'
