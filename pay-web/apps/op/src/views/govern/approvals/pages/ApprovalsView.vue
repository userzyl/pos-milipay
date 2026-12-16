<script setup lang="ts">
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import ApprovalsPanel from '../../ApprovalsPanel.vue'

/**
 * P-OP-11 审批中心（独立页面）。
 *
 * 从 `GovernView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 *
 * 三个权限判定与旧聚合页保持一致（**语义不变**，只是搬到页面层）：
 *   - `canDecide`：能点"通过/驳回"（`gov.approval.write` 且非只读）；
 *   - `canExecuteApproval`：执行权，与审批权**分开判** ——
 *     需求 §3.11 的两步分离在权限上也必须分开，否则"通过 ≠ 执行"就只剩界面上的两步；
 *   - `readonly`：只读会话下不渲染写按钮。
 */
const auth = session().auth
const readonly = auth.readonly === true
const canRead = auth.can('gov.approval.read')
const canDecide = auth.can('gov.approval.write') && !readonly
const canExecuteApproval = auth.can('gov.approval.execute') && !readonly
</script>

<template>
  <CrudPage
    title="审批中心"
    description="所有需要签字的动作都在这里：费率、限额、注销、超额退款。通过只代表允许执行，不等于已生效。"
  >
    <template #meta>
      <p class="approvals__note">
        通过 ≠ 生效：通过只改单据状态，目标对象的变更由下游业务系统执行并回写。
      </p>
    </template>

    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「审批中心」的读取权限。审批权与执行权是两个独立权限码，请向管理员分别申请。"
    />
    <ApprovalsPanel
      v-else
      :can-decide="canDecide"
      :can-execute-approval="canExecuteApproval"
      :readonly="readonly"
    />

    <template #band>
      <div class="approvals-band__item">
        <span class="approvals-band__label">通过 ≠ 生效</span>
        <p class="approvals-band__hint">
          通过只改单据状态；费率、限额等目标对象由下游业务系统执行并回写结果。
        </p>
      </div>
      <div class="approvals-band__item">
        <span class="approvals-band__label">审批权与执行权分开</span>
        <p class="approvals-band__hint">
          批准"该不该做"的人不一定该有权限让改动落地，两个权限码独立授权。
        </p>
      </div>
      <div class="approvals-band__item">
        <span class="approvals-band__label">驳回也要写意见</span>
        <p class="approvals-band__hint">
          驳回意见会展示给申请人，是申诉与复核的唯一依据，不能不写。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.approvals__note {
  margin: var(--space-2) 0 0;
  color: var(--warn);
  font-size: var(--text-label-sm);
  line-height: 1.6;
}

.approvals-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.approvals-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.approvals-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
