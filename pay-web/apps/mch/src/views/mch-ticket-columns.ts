import type { PayTableColumn } from '@pos-web/ui'

/** P-MC-11 工单列定义。 */
export const mchTicketColumns: readonly PayTableColumn[] = [
  { key: 'ticket_no', title: '工单号', dataIndex: 'ticket_no', width: 160 },
  { key: 'ticket_type', title: '类型', dataIndex: 'ticket_type', width: 100 },
  { key: 'priority', title: '优先级', dataIndex: 'priority', width: 90 },
  { key: 'subject', title: '主题', dataIndex: 'subject', width: 220 },
  { key: 'status', title: '状态', dataIndex: 'status', width: 100 },
  { key: 'first_resp_deadline', title: '首响时限', dataIndex: 'first_resp_deadline', width: 170 },
  { key: 'actions', title: '操作', dataIndex: 'actions', width: 90 }
]
