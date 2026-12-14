import { roleEditable, type RoleRow } from '@/api/approval-execute'

/**
 * 角色操作提示（需求 §3.9）。
 *
 * 写接口已落地：自建角色可新建/改权限/停用/启用；内置角色锁定。
 * 提示只解释"为什么这个动作可用/不可用"，不再把按钮藏起来。
 */
export function roleOpsNotice(role: RoleRow): string {
  const editable = roleEditable(role)
  if (!editable.editable) return editable.reason
  if (role.status !== 'ACTIVE') {
    return '角色已停用；启用不恢复历史权限集合，只恢复当前版本。'
  }
  if (role.account_count > 0) {
    return `有 ${role.account_count} 个账号使用此角色；停用前必须先把账号迁到其他角色。`
  }
  return '自建角色可改权限并生成新版本，已登录会话在下一次令牌刷新时生效。'
}

/** 面板顶部统一说明。 */
export const ROLE_PANEL_NOTICE =
  '租户自建角色只能从平台已发布权限点勾选，且必须是管理员角色子集；不可删除，只能停用。'
