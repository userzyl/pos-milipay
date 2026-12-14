import type { PayStatItem } from '@pos-web/ui'
import { jobConstraints, type JobDefinitionRow } from '@/api/job-definition'

/**
 * 任务定义概览统计（`JobDefinitionsView` 的纯计算，独立成文件便于单测）。
 *
 * 四个数字各对应一条管理决策：
 * - 任务定义：编码写进执行记录与审计，创建后不可改；
 * - 资金类：后端字段 financial，改 cron 须审批 + 双人确认；
 * - 带约束：由 exclusive_duty / financial 派生，不是后端字段；
 * - 已停用：停用不改历史执行记录，重新启用沿用原定义。
 */
export function jobStats(rows: readonly JobDefinitionRow[]): readonly PayStatItem[] {
  const fund = rows.filter((row) => row.financial).length
  const constrained = rows.filter((row) => jobConstraints(row).length > 0).length
  const disabled = rows.filter((row) => row.status === 'DISABLED').length
  return [
    {
      label: '任务定义',
      value: String(rows.length),
      unit: '个',
      hint: '任务编码写进执行记录与审计，创建后不可改'
    },
    {
      label: '资金类',
      value: String(fund),
      unit: '个',
      tone: 'warn',
      hint: '资金类任务改 cron 须审批单号 + 双人确认'
    },
    {
      label: '带约束',
      value: String(constrained),
      unit: '个',
      tone: constrained > 0 ? 'warn' : 'neutral',
      hint: '唯一职责停用核验 / 资金类双人（由后端字段派生）'
    },
    {
      label: '已停用',
      value: String(disabled),
      unit: '个',
      tone: 'neutral',
      hint: '停用不改历史执行记录，重新启用沿用原定义'
    }
  ]
}
