import type { PayTableColumn } from '@pos-web/ui'

/**
 * 表格单元格取值（尊重 `dataIndex`）。
 *
 * 为什么需要这个函数：`PayDataTable` 的 `bodyCell` 插槽只给 `column` 与 `record`，
 * 页面若直接写 `record[column.key]` 取值，**凡是 key ≠ dataIndex 的列都会取到 undefined**。
 * 而"展示串"列恰恰必须这么写（`created_at` → `created_at_text`、
 * `dimension` → `dimension_value`），于是这类列会静默变成 `—`——
 * 数据在、接口对、页面空白，是最难在 QA 阶段发现的一类缺陷。
 *
 * 这个函数是本地兜底。根治要在 `PayDataTable` 的插槽里额外透出 `text`
 * （组件内部已有 `cellText()`，只是没给插槽）——那是 `packages/ui` 的改动，
 * 需要主理人批准，已单独上报。
 */
export function cell(record: Record<string, unknown>, column: PayTableColumn): unknown {
  return record[column.dataIndex ?? column.key]
}
