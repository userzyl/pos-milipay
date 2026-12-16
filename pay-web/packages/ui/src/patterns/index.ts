/**
 * @pos-web/ui/patterns —— 标准 CRUD 范式骨架（规范 §6）。
 *
 * 这些组件只做布局与交互壳，**不取数、不判权限、不持业务状态**：
 * 数据、权限裁剪、加载态由页面传入。
 *
 * 与既有 `components/` 的分工：
 *   - `PayQueryForm` / `PayDrawer` / `PayTabs` 是二期基座，保留兼容；
 *   - 本目录是 V7 新增的**页面套件**，页面按 §6.0 的骨架组合它们。
 */

export { default as ConfirmDialog } from './ConfirmDialog.vue'
export type { ConfirmLevel } from './ConfirmDialog.vue'
export { default as CrudPage } from './CrudPage.vue'
export { default as DetailPanel } from './DetailPanel.vue'
export type { DetailSection } from './DetailPanel.vue'
export { default as FormDrawer } from './FormDrawer.vue'
export { default as ListToolbar } from './ListToolbar.vue'
export type { FilterChip } from './ListToolbar.vue'
export { default as PageTabs } from './PageTabs.vue'
export type { PageTabItem } from './PageTabs.vue'
export { default as SegmentedControl } from './SegmentedControl.vue'
export type { SegmentedItem } from './SegmentedControl.vue'
