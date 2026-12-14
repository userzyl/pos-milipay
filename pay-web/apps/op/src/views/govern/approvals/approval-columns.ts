import type { PayTableColumn } from '@pos-web/ui'

/**
 * 审批中心的列定义与状态筛选项。
 *
 * 单独成文件而不是写在 `.vue` 里：这两份都是**配置**，改动频率与页面逻辑不同步。
 * 尤其列宽——它随文案长度调整，而逻辑改动时不该顺带碰它。
 */

export const APPROVAL_COLUMNS: readonly PayTableColumn[] = [
  { key: 'approval_no', title: '审批单号', dataIndex: 'approval_no', width: 170 },
  { key: 'target_type', title: '对象类型', dataIndex: 'target_type', width: 100 },
  { key: 'target_name', title: '被审对象', dataIndex: 'target_name', width: 170 },
  { key: 'change_summary', title: '变更内容', dataIndex: 'change_summary', width: 210 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 130 },
  { key: 'applicant', title: '申请人', dataIndex: 'applicant', width: 110 },
  { key: 'created_at', title: '提交时间', dataIndex: 'created_at', width: 170 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 230 }
]

/**
 * 状态筛选项。
 *
 * `APPROVED` 的文案必须是「已通过·待执行」而不是「已通过」——
 * 筛选器上写「已通过」，用户会以为筛出来的是已生效的单据。
 */
export const APPROVAL_STATUS_OPTIONS = [
  { value: '', label: '全部' },
  { value: 'PENDING', label: '待审批' },
  { value: 'APPROVED', label: '已通过·待执行' },
  { value: 'EXECUTE_FAILED', label: '执行失败' },
  { value: 'EXECUTED', label: '已执行' },
  { value: 'REJECTED', label: '已驳回' }
] as const

/** 空态说明：必须回答"为什么空"+"怎么才会有"。 */
export const APPROVAL_EMPTY_TEXT =
  '当前没有审批单。审批单由费率调整、限额变更、退款申请等写操作发起，发起后才会出现在这里；' +
  '若刚发起了操作却看不到，请确认是否在别的租户下提交。'
