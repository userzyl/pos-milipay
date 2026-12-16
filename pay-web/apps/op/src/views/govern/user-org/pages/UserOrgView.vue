<script setup lang="ts">
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import UserOrgPanel from '../../UserOrgPanel.vue'

/**
 * P-OP-11 人员（独立页面）。
 *
 * 从 `GovernView.vue` 的页签视图拆出。人员是"组织树上的一个节点"，
 * 与账号的区别：人员是 HR 意义上的在职记录，账号是系统登录凭据；
 * 一个人可以没有账号（如只做审批签字的领导）。
 */
const auth = session().auth
const canRead = auth.can('sys.user.read')
</script>

<template>
  <CrudPage
    title="人员"
    description="组织树上的在职人员。人员与账号不同：人员是在职记录，账号是登录凭据，一个人可以没有账号。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「人员」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <UserOrgPanel v-else />

    <template #band>
      <div class="user-org-band__item">
        <span class="user-org-band__label">人员与账号的区别</span>
        <p class="user-org-band__hint">
          人员是在职记录（有部门、有岗位），账号是登录凭据（有密码、有角色）。两者不是一一对应。
        </p>
      </div>
      <div class="user-org-band__item">
        <span class="user-org-band__label">离职不等于销号</span>
        <p class="user-org-band__hint">
          人员离职后账号应停用但保留；直接删人会断开审计记录里的人名。
        </p>
      </div>
      <div class="user-org-band__item">
        <span class="user-org-band__label">调岗的影响</span>
        <p class="user-org-band__hint">
          调岗改的是人员所属部门与岗位；权限随角色走，需要同步调整账号角色才会生效。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.user-org-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.user-org-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.user-org-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
