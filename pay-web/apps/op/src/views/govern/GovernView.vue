<script setup lang="ts">
import { computed, ref } from 'vue'
import { PayTabs, type PayTabItem } from '@pos-web/ui'
import { session } from '@/stores/instance'
import AccountsPanel from './AccountsPanel.vue'
import ActAsPanel from './ActAsPanel.vue'
import ApprovalsPanel from './ApprovalsPanel.vue'
import DeptPanel from './DeptPanel.vue'
import GovernAlertPanel from './GovernAlertPanel.vue'
import GovernConfigPanel from './GovernConfigPanel.vue'
import GovernJobPanel from './GovernJobPanel.vue'
import MenuConfigView from './MenuConfigView.vue'
import PostPanel from './PostPanel.vue'
import RolesPanel from './RolesPanel.vue'
import UserOrgPanel from './UserOrgPanel.vue'

/** P-OP-11 平台治理：账号 / 角色 / 审批 / 配置公告 / 告警工单 / 任务通知，按权限码裁剪页签。 */
const auth = session().auth
const readonly = auth.readonly === true
const canAccounts = auth.can('gov.account.read')
const canRoles = auth.can('gov.role.read')
const canApprovals = auth.can('gov.approval.read')
const canDecide = auth.can('gov.approval.write') && !readonly
/**
 * 执行权与审批权分开判。
 *
 * 需求 §3.11 的两步分离在权限上也必须分开：批准"该不该做"的人，
 * 不一定该有权限让改动真的落地。合成一个码时，两步分离就只剩界面上的两步。
 */
const canExecuteApproval = auth.can('gov.approval.execute') && !readonly
const canConfig = auth.can('gov.config.read') || auth.can('gov.announcement.page')
const canAlert = auth.can('gov.alert.read') || auth.can('gov.ticket.read')
const canJob = auth.can('job.definition.read') || auth.can('notify.message.read')
const canActAs = auth.can('gov.actas.apply') || auth.can('gov.actas.approve')
const canMenus = auth.can('sys.menu.read')
const canDept = auth.can('sys.dept.read')
const canPost = auth.can('sys.post.read')
const canUsers = auth.can('sys.user.read')

type TabKey =
  | 'account'
  | 'user-org'
  | 'dept'
  | 'post'
  | 'role'
  | 'menu'
  | 'approval'
  | 'actas'
  | 'config'
  | 'alert'
  | 'job'

const defs: readonly { key: TabKey; label: string; show: boolean }[] = [
  { key: 'account', label: '账号', show: canAccounts },
  { key: 'user-org', label: '人员', show: canUsers },
  { key: 'dept', label: '部门', show: canDept },
  { key: 'post', label: '岗位', show: canPost },
  { key: 'role', label: '角色', show: canRoles },
  { key: 'menu', label: '菜单配置', show: canMenus },
  { key: 'approval', label: '审批', show: canApprovals },
  { key: 'actas', label: '代操作', show: canActAs },
  { key: 'config', label: '配置与公告', show: canConfig },
  { key: 'alert', label: '告警与工单', show: canAlert },
  { key: 'job', label: '任务与通知', show: canJob }
]

const tabs = computed<readonly PayTabItem[]>(() =>
  defs.filter((def) => def.show).map((def) => ({ key: def.key, label: def.label }))
)
const active = ref<TabKey>(defs.find((def) => def.show)?.key ?? 'account')
</script>

<template>
  <section class="page">
    <header class="page__header">
      <div>
        <h1 class="page__title">平台治理</h1>
        <p class="page__hint">
          账号与角色定权限边界，审批定谁签字，配置与公告定对外口径，告警与任务定线上是否还在可控范围。
        </p>
      </div>
    </header>

    <PayTabs v-if="tabs.length > 1" v-model="active" :items="tabs" label="治理模块" />

    <AccountsPanel v-if="active === 'account' && canAccounts" />
    <UserOrgPanel v-else-if="active === 'user-org' && canUsers" />
    <DeptPanel v-else-if="active === 'dept' && canDept" />
    <PostPanel v-else-if="active === 'post' && canPost" />
    <RolesPanel v-else-if="active === 'role' && canRoles" />
    <MenuConfigView v-else-if="active === 'menu' && canMenus" />
    <ApprovalsPanel
      v-else-if="active === 'approval' && canApprovals"
      :can-decide="canDecide"
      :can-execute-approval="canExecuteApproval"
      :readonly="readonly"
    />
    <ActAsPanel v-else-if="active === 'actas' && canActAs" />
    <GovernConfigPanel v-else-if="active === 'config' && canConfig" />
    <GovernAlertPanel v-else-if="active === 'alert' && canAlert" />
    <GovernJobPanel v-else-if="active === 'job' && canJob" />

    <p v-if="tabs.length === 0" class="page__empty">当前账号没有治理模块的访问权限。</p>
  </section>
</template>

<style scoped>
.page__header {
  margin-bottom: 16px;
}

.page__hint {
  margin: 0;
  color: var(--ink-3);
  font-size: var(--text-label);
  line-height: 1.7;
}

.page__empty {
  color: var(--ink-3);
}
</style>
