import type { PayTableColumn } from '@pos-web/ui'

/**
 * 角色列表的列定义与文案（需求 §3.11、§15.1）。
 *
 * 单独成文件的原因与账号侧同：列宽随文案调整，调整时不该顺带碰权限逻辑。
 */

export const SCOPE_LABEL: Readonly<Record<string, string>> = {
  PLATFORM: '平台',
  SERVICE_PROVIDER: '服务商',
  MERCHANT: '商户',
  DIRECT_MERCHANT: '直连商户',
  SELF: '仅本人',
  DEPT: '本部门'
}

export const ROLE_COLUMNS: readonly PayTableColumn[] = [
  { key: 'role_code', title: '角色编码', dataIndex: 'role_code', width: 170 },
  { key: 'role_name', title: '角色名称', dataIndex: 'role_name', width: 150 },
  { key: 'data_scope', title: '数据域', dataIndex: 'data_scope', width: 100 },
  { key: 'permission_count', title: '权限点', dataIndex: 'permission_count', width: 90, align: 'right' },
  { key: 'kind', title: '类型', dataIndex: 'builtin', width: 90 },
  { key: 'account_count', title: '在用账号', dataIndex: 'account_count', width: 100, align: 'right' },
  // 这一列承载"只读说明 + 约束"，需要比其他列宽一倍：说明文字折行后与相邻列错位会很难读。
  { key: 'actions', title: '说明与约束', dataIndex: 'actions', width: 300 }
]

/** 空态文案：区分"一个角色都没有"与"只有内置角色"两种成因，并讲明当前不能新建。 */
export function roleEmptyText(builtinCount: number): string {
  return builtinCount > 0
    ? '当前只有内置角色，暂无可自定义的角色。后端目前只提供角色查询，不能在此新建；新增角色需要先补齐写入接口。'
    : '还没有任何角色。角色是权限点的集合，账号通过角色获得能力；当前后端只提供查询，创建入口暂不开放。'
}
