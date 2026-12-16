<script setup lang="ts">
import { onMounted } from 'vue'
import { CrudPage, PayPageState } from '@pos-web/ui'
import { session } from '@/stores/instance'
import RolesPanel from '../../RolesPanel.vue'

/**
 * 角色与权限（独立页面）。
 *
 * 从 `GovernView.vue` 的页签视图拆出（用户裁决：页内页签全部删除，功能只从侧栏进）。
 * 本页只做壳与权限判定，业务逻辑在 `RolesPanel.vue`。
 * 权限码 `gov.role.read` 独立裁剪，只持该码的岗位可从侧栏直达。
 */
const auth = session().auth
const canRead = auth.can('gov.role.read')

onMounted(() => {
  /* 面板自己取数 */
})
</script>

<template>
  <CrudPage
    title="角色与权限"
    description="角色是权限的集合。账号通过角色获得权限，而不是直接挂权限码，这样调岗时只改角色。"
  >
    <PayPageState
      v-if="!canRead"
      state="forbidden"
      description="当前账号没有「角色与权限」的读取权限。该权限独立于同级其他页面，请向管理员单独申请。"
    />
    <RolesPanel v-else />

    <template #band>
      <div class="govern-roles-band__item">
        <span class="govern-roles-band__label">内置角色不可改</span>
        <p class="govern-roles-band__hint">内置角色的权限集属岗位职责，改动会让既有账号静默获得新能力，因此锁死。</p>
      </div>
      <div class="govern-roles-band__item">
        <span class="govern-roles-band__label">权限码决定接口</span>
        <p class="govern-roles-band__hint">角色授权只决定"看到哪些菜单"，真正的接口权限仍由权限码校验。</p>
      </div>
      <div class="govern-roles-band__item">
        <span class="govern-roles-band__label">角色调整需审批</span>
        <p class="govern-roles-band__hint">提升权限的变更要走审批，降权可即时生效。</p>
      </div>
    </template>
  </CrudPage>
</template>

<style scoped>
.govern-roles-band__item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.govern-roles-band__label {
  color: var(--ink-3);
  font-weight: var(--weight-semibold);
  font-size: var(--text-label-sm);
  letter-spacing: 0.04em;
}

.govern-roles-band__hint {
  margin: 0;
  color: var(--ink-4);
  font-size: var(--text-micro);
  line-height: 1.7;
}
</style>
