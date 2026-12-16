<script setup lang="ts">
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import AccountsPanel from '../../AccountsPanel.vue'

/**
 * P-OP-11 账号（独立页面）。
 *
 * 从 `GovernView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 人员 / 部门 / 岗位各自独立成页，本页只管账号本身。
 */
const auth = session().auth
const canRead = auth.can('gov.account.read')
</script>

<template>
  <CrudPage
    title="账号"
    description="谁能登录平台、属于哪个主体、有哪些角色。账号通过角色获得权限，不直接挂权限码。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「账号」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <AccountsPanel v-else />

    <template #band>
      <div class="accounts-band__item">
        <span class="accounts-band__label">账号不可删除</span>
        <p class="accounts-band__hint">
          账号只能停用，不能物理删除——历史操作的审计记录必须还能追溯到人。
        </p>
      </div>
      <div class="accounts-band__item">
        <span class="accounts-band__label">停用前要交接</span>
        <p class="accounts-band__hint">
          名下有未完成的审批与工单时，停用会中断这些流程，必须先交接给他人。
        </p>
      </div>
      <div class="accounts-band__item">
        <span class="accounts-band__label">重置密码不等于恢复权限</span>
        <p class="accounts-band__hint">
          重置密码只给一个新的临时密码；权限仍按角色计算，不会因重置而扩大。
        </p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.accounts-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.accounts-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.accounts-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
